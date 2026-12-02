package com.wms.ai;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * 本地模型文件定位工具（阶段2 共用）。
 *
 * <p>VSCode 里既可能从工作区根目录启动（user.dir = wms-vscode），
 * 也可能从后端模块目录启动（user.dir = wms-vscode/pressure-wms-backend），
 * 因此同一份配置需要在两种工作目录下都能找到模型。</p>
 *
 * <p>模型是外部权重文件，体积几十 MB，不进 Git 仓库，见 docs/stage2/MODELS.md。</p>
 */
public final class ModelPathResolver {

    private ModelPathResolver() {
    }

    /** 按候选顺序查找，返回绝对路径；找不到返回 null（调用方自行降级） */
    public static Path resolve(String configured) {
        if (configured == null || configured.trim().isEmpty()) {
            return null;
        }
        String raw = configured.trim();
        List<String> candidates = new ArrayList<>();
        candidates.add(raw);
        if (raw.startsWith("../")) {
            candidates.add(raw.substring(3));
        } else {
            candidates.add("../" + raw);
            candidates.add("pressure-wms-backend/" + raw);
        }
        Path cwd = Paths.get(System.getProperty("user.dir"));
        for (String candidate : candidates) {
            Path path = Paths.get(candidate);
            if (!path.isAbsolute()) {
                path = cwd.resolve(path).normalize();
            }
            if (Files.isRegularFile(path)) {
                return path.toAbsolutePath().normalize();
            }
        }
        return null;
    }
}
