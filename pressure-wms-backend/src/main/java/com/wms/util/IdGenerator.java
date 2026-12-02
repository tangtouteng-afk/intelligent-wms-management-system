package com.wms.util;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;

/**
 * 统一业务单号 / 批次号 / 档案编码生成器。
 *
 * <p>特性：
 * <ul>
 *   <li>启动时基于当日秒数初始化种子，避免服务在同一天内重启后从 0001 重新编号导致数据库唯一索引冲突；</li>
 *   <li>按业务前缀独立维护原子序列，线程安全且严格控制在数据库各列 VARCHAR 长度上限内（如 supplier_code &lt;= 20）。</li>
 * </ul>
 */
public class IdGenerator {

    private static final DateTimeFormatter DATE_8 = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter DATE_6 = DateTimeFormatter.ofPattern("yyMMdd");

    private static final ConcurrentHashMap<String, AtomicInteger> COUNTERS = new ConcurrentHashMap<>();
    private static volatile String currentDay = LocalDateTime.now().format(DATE_8);
    private static volatile BiFunction<String, String, Long> distributedSequenceProvider;

    /**
     * 注入分布式自增序列提供器（入参：key, yyyyMMdd；返回正整数序号，返回 null 表示降级为本地发号）。
     */
    public static void setDistributedSequenceProvider(BiFunction<String, String, Long> provider) {
        distributedSequenceProvider = provider;
    }

    private static int nextSeq(String key) {
        String today = LocalDateTime.now().format(DATE_8);
        BiFunction<String, String, Long> provider = distributedSequenceProvider;
        if (provider != null) {
            try {
                Long remoteSeq = provider.apply(key, today);
                if (remoteSeq != null && remoteSeq > 0L) {
                    return Math.floorMod(remoteSeq.intValue(), 100000);
                }
            } catch (Exception ignored) {
                // Redis 异常时静默降级为进程内原子计数器
            }
        }
        if (!today.equals(currentDay)) {
            synchronized (IdGenerator.class) {
                if (!today.equals(currentDay)) {
                    COUNTERS.clear();
                    currentDay = today;
                }
            }
        }
        AtomicInteger counter = COUNTERS.computeIfAbsent(
                key, k -> new AtomicInteger(initialSeed()));
        return Math.floorMod(counter.incrementAndGet(), 100000);
    }

    private static int initialSeed() {
        int sec = LocalTime.now().toSecondOfDay();
        int millisPart = (int) (System.currentTimeMillis() % 10);
        return (sec * 10 + millisPart) % 90000 + 10000;
    }

    private static String generateCompact8(String prefix) {
        String date = LocalDateTime.now().format(DATE_8);
        int seq = nextSeq(prefix);
        return prefix + date + String.format("%05d", seq);
    }

    private static String generateDashed8(String prefix) {
        String date = LocalDateTime.now().format(DATE_8);
        int seq = nextSeq(prefix);
        return prefix + "-" + date + "-" + String.format("%05d", seq);
    }

    private static String generateDashed6(String prefix) {
        String date = LocalDateTime.now().format(DATE_6);
        int seq = nextSeq(prefix);
        return prefix + "-" + date + "-" + String.format("%05d", seq);
    }

    /** 入库单号：INB + yyyyMMdd + 5位防撞序号（16位） */
    public static String generateInboundNo() {
        return generateCompact8("INB");
    }

    /** 出库单号：OUT + yyyyMMdd + 5位防撞序号（16位） */
    public static String generateOutboundNo() {
        return generateCompact8("OUT");
    }

    /** 领料单号：LL + yyyyMMdd + 5位防撞序号（15位） */
    public static String generatePickNo() {
        return generateCompact8("LL");
    }

    /** 领料申请编号：PA-yyyyMMdd-xxxxx（17位） */
    public static String generatePickApplicationNo() {
        return generateDashed8("PA");
    }

    /** 生产工单号：WO-yyyyMMdd-xxxxx（17位） */
    public static String generateWorkOrderNo() {
        return generateDashed8("WO");
    }

    /** 采购订单号：PO + yyyyMMdd + 5位防撞序号（15位） */
    public static String generatePurchaseOrderNo() {
        return generateCompact8("PO");
    }

    /** ERP关联采购单号：ERP-yyyyMMdd-xxxxx（18位） */
    public static String generateErpPoNo() {
        return generateDashed8("ERP");
    }

    /** 盘点单号：COUNT + yyyyMMdd + 5位防撞序号（18位） */
    public static String generateCountNo() {
        return generateCompact8("COUNT");
    }

    /** 来料检验单号：QC + yyyyMMdd + 5位防撞序号（15位） */
    public static String generateQcNo() {
        return generateCompact8("QC");
    }

    /** 成品质检记录编号：PQC + yyyyMMdd + 5位防撞序号（16位） */
    public static String generateProductQcNo() {
        return generateCompact8("PQC");
    }

    /** 追溯编号：TR-yyyyMMdd-xxxxx（17位） */
    public static String generateTraceNo() {
        return generateDashed8("TR");
    }

    /** 原料入库批次号：BATCH-yyyyMMdd-xxxxx（20位） */
    public static String generateRawBatchNo() {
        return generateDashed8("BATCH");
    }

    /** 成品生产批次号：PB-yyyyMMdd-xxxxx（17位） */
    public static String generateProductBatchNo() {
        return generateDashed8("PB");
    }

    /** 成品序列号：SN-yyyyMMdd-xxxxx（17位） */
    public static String generateSerialNo() {
        return generateDashed8("SN");
    }

    /** 销售订单号：SO-yyyyMMdd-xxxxx（17位） */
    public static String generateSalesOrderNo() {
        return generateDashed8("SO");
    }

    /** 物料编码：MAT-yyMMdd-xxxxx（16位，<= 30） */
    public static String generateMaterialCode() {
        return generateDashed6("MAT");
    }

    /** 供应商编码：SUP-yyMMdd-xxxxx（16位，<= 20） */
    public static String generateSupplierCode() {
        return generateDashed6("SUP");
    }

    /**
     * 根据类型标识统一生成对应业务编码
     */
    public static String generateByType(String type) {
        if (type == null || type.trim().isEmpty()) {
            return generateDashed8("NO");
        }
        switch (type.trim().toUpperCase(Locale.ROOT)) {
            case "INBOUND":
                return generateInboundNo();
            case "OUTBOUND":
                return generateOutboundNo();
            case "PICK":
            case "PICK_DOC":
                return generatePickNo();
            case "PICK_APP":
                return generatePickApplicationNo();
            case "WORK_ORDER":
                return generateWorkOrderNo();
            case "PO":
                return generatePurchaseOrderNo();
            case "ERP_PO":
                return generateErpPoNo();
            case "COUNT":
                return generateCountNo();
            case "QC":
                return generateQcNo();
            case "PQC":
                return generateProductQcNo();
            case "TRACE":
                return generateTraceNo();
            case "RAW_BATCH":
            case "BATCH":
                return generateRawBatchNo();
            case "PRODUCT_BATCH":
                return generateProductBatchNo();
            case "SERIAL_NO":
            case "SERIAL":
                return generateSerialNo();
            case "SALES_ORDER":
                return generateSalesOrderNo();
            case "MATERIAL":
                return generateMaterialCode();
            case "SUPPLIER":
                return generateSupplierCode();
            default:
                return generateDashed6("COD");
        }
    }

    public static void resetCounter() {
        COUNTERS.clear();
    }

    public static int getCurrentSeq() {
        return COUNTERS.values().stream().mapToInt(AtomicInteger::get).max().orElse(0);
    }
}
