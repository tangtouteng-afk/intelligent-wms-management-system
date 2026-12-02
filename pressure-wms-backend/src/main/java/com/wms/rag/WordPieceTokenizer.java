package com.wms.rag;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * BERT / BGE 中文 WordPiece 分词器（纯 JDK 实现，不引入 transformers / tokenizers 依赖）。
 *
 * <p>流程：NFD 去声调 + 转小写 → 中文逐字切分、英文按空格/标点成词 →
 * 最长匹配优先的 WordPiece → [CLS] ... [SEP] → 定长 padding，
 * 输出 input_ids / attention_mask / token_type_ids 三个 int64 数组。</p>
 */
public class WordPieceTokenizer {

    private final Map<String, Integer> vocab = new LinkedHashMap<>();
    private final int maxSeqLength;
    private final int clsId;
    private final int sepId;
    private final int unkId;
    private final int padId;

    public WordPieceTokenizer(Path vocabPath, int maxSeqLength) throws IOException {
        this.maxSeqLength = maxSeqLength;
        try (BufferedReader reader = Files.newBufferedReader(vocabPath, StandardCharsets.UTF_8)) {
            String line;
            int index = 0;
            while ((line = reader.readLine()) != null) {
                vocab.put(line, index++);
            }
        }
        if (vocab.isEmpty()) {
            throw new IOException("词表为空：" + vocabPath);
        }
        this.clsId = idOf("[CLS]");
        this.sepId = idOf("[SEP]");
        this.unkId = idOf("[UNK]");
        this.padId = idOf("[PAD]");
    }

    private int idOf(String token) {
        Integer value = vocab.get(token);
        return value == null ? 0 : value;
    }

    public int getMaxSeqLength() {
        return maxSeqLength;
    }

    public int getVocabSize() {
        return vocab.size();
    }

    public Tokenized tokenize(String text) {
        List<String> pieces = new ArrayList<>();
        pieces.add("[CLS]");
        for (String word : basicTokens(text)) {
            for (String piece : wordPiece(word)) {
                if (pieces.size() >= maxSeqLength - 1) {
                    break;
                }
                pieces.add(piece);
            }
            if (pieces.size() >= maxSeqLength - 1) {
                break;
            }
        }
        pieces.add("[SEP]");

        int length = pieces.size();
        long[] inputIds = new long[maxSeqLength];
        long[] attentionMask = new long[maxSeqLength];
        long[] tokenTypeIds = new long[maxSeqLength];
        for (int i = 0; i < length; i++) {
            Integer id = vocab.get(pieces.get(i));
            inputIds[i] = id == null ? unkId : id;
            attentionMask[i] = 1L;
        }
        for (int i = length; i < maxSeqLength; i++) {
            inputIds[i] = padId;
        }
        return new Tokenized(inputIds, attentionMask, tokenTypeIds, length);
    }

    /** [CLS] 与 [SEP] 的 id 可通过 tokenize("") 得到，这里保留供调用方核对 */
    public int getClsId() {
        return clsId;
    }

    public int getSepId() {
        return sepId;
    }

    private List<String> basicTokens(String text) {
        String normalized = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
        List<String> tokens = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (Character.isWhitespace(c)) {
                flush(tokens, word);
            } else if (isCjk(c) || isPunctuation(c)) {
                flush(tokens, word);
                tokens.add(String.valueOf(c));
            } else {
                word.append(c);
            }
        }
        flush(tokens, word);
        return tokens;
    }

    private static void flush(List<String> tokens, StringBuilder word) {
        if (word.length() > 0) {
            tokens.add(word.toString());
            word.setLength(0);
        }
    }

    private static boolean isCjk(char c) {
        return (c >= '\u4e00' && c <= '\u9fff') || (c >= '\u3400' && c <= '\u4dbf');
    }

    private static boolean isPunctuation(char c) {
        return !Character.isLetterOrDigit(c) && c != '_';
    }

    private List<String> wordPiece(String word) {
        List<String> result = new ArrayList<>();
        int start = 0;
        while (start < word.length()) {
            int end = word.length();
            String matched = null;
            while (start < end) {
                String candidate = word.substring(start, end);
                if (start > 0) {
                    candidate = "##" + candidate;
                }
                if (vocab.containsKey(candidate)) {
                    matched = candidate;
                    break;
                }
                end--;
            }
            if (matched == null) {
                result.clear();
                result.add("[UNK]");
                return result;
            }
            result.add(matched);
            start = end;
        }
        return result;
    }

    /** 一次分词结果，数组长度固定为 maxSeqLength，便于直接构造 ONNX 输入张量 */
    public static class Tokenized {
        public final long[] inputIds;
        public final long[] attentionMask;
        public final long[] tokenTypeIds;
        /** 有效 token 数（含 [CLS] / [SEP]），padding 之外 */
        public final int length;

        Tokenized(long[] inputIds, long[] attentionMask, long[] tokenTypeIds, int length) {
            this.inputIds = inputIds;
            this.attentionMask = attentionMask;
            this.tokenTypeIds = tokenTypeIds;
            this.length = length;
        }
    }
}
