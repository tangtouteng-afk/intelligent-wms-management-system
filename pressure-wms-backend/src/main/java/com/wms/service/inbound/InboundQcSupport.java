package com.wms.service.inbound;

import com.wms.common.exception.BusinessException;
import com.wms.dto.QcRequest;
import com.wms.entity.InboundDetail;
import com.wms.entity.InboundDocument;
import com.wms.entity.QcRecord;
import com.wms.enums.InboundStatusEnum;
import com.wms.enums.QcResultEnum;
import com.wms.mapper.InboundDetailMapper;
import com.wms.mapper.InboundDocumentMapper;
import com.wms.mapper.QcRecordMapper;
import com.wms.util.IdGenerator;
import com.wms.util.ShiroUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 入库来料质检提审、执行与状态判断（参与调用方事务）。 */
@Slf4j
@RequiredArgsConstructor
public final class InboundQcSupport {

    private final InboundDocumentMapper inboundDocumentMapper;
    private final InboundDetailMapper inboundDetailMapper;
    private final QcRecordMapper qcRecordMapper;

    public void submitQc(Long inboundId) {
        InboundDocument document = inboundDocumentMapper.selectByIdForUpdate(inboundId);
        if (document == null) {
            throw new BusinessException("入库单不存在");
        }
        if (!InboundStatusEnum.DRAFT.getCode().equals(document.getStatus())) {
            throw new BusinessException("只有草稿状态的入库单才能提交质检，当前状态：" + document.getStatus());
        }

        List<InboundDetail> details = inboundDetailMapper.selectByInboundId(inboundId);
        if (details == null || details.isEmpty()) {
            throw new BusinessException("入库单没有明细，无法提交质检");
        }

        document.setStatus(InboundStatusEnum.QC_PENDING.getCode());
        inboundDocumentMapper.updateById(document);

        log.info("入库单提交质检成功，入库单号：{}", document.getInboundNo());
    }

    public void executeQc(Long inboundId, List<QcRequest> qcResults) {
        InboundDocument document = inboundDocumentMapper.selectByIdForUpdate(inboundId);
        if (document == null) {
            throw new BusinessException("入库单不存在");
        }
        if (!InboundStatusEnum.QC_PENDING.getCode().equals(document.getStatus())) {
            throw new BusinessException("只有待检验状态的入库单才能执行质检，当前状态：" + document.getStatus());
        }
        if (qcResults == null || qcResults.isEmpty()) {
            throw new BusinessException("质检结果不能为空");
        }

        boolean allPass = true;
        Map<Long, InboundDetail> remaining = inboundDetailMapper.selectByInboundId(inboundId).stream()
                .collect(Collectors.toMap(InboundDetail::getDetailId, d -> d));
        if (remaining.size() != qcResults.size()) {
            throw new BusinessException("每条入库明细都需要一项质检结果");
        }
        Long qcStaffId = ShiroUtils.getCurrentUserId();
        for (QcRequest qc : qcResults) {
            InboundDetail detail = qc == null ? null : remaining.remove(qc.getInboundDetailId());
            if (detail == null) {
                throw new BusinessException("质检明细重复或不属于本单");
            }
            String qcResult = qc.getQcResult();
            BigDecimal sampleQuantity = qc.getSampleQuantity();
            BigDecimal defectQuantity = qc.getDefectQuantity();
            if (!QcResultEnum.PASS.getCode().equals(qcResult) && !QcResultEnum.REJECT.getCode().equals(qcResult)) {
                throw new BusinessException("来料质检结果须为合格或不合格");
            }
            if (sampleQuantity == null || sampleQuantity.signum() <= 0 || sampleQuantity.compareTo(detail.getQuantity()) > 0
                    || defectQuantity == null || defectQuantity.signum() < 0 || defectQuantity.compareTo(sampleQuantity) > 0) {
                throw new BusinessException("抽检数量或缺陷数量超出入库明细范围");
            }

            detail.setQcResult(qcResult);
            inboundDetailMapper.updateById(detail);

            QcRecord record = new QcRecord();
            record.setInboundDetailId(detail.getDetailId());
            record.setQcNo(IdGenerator.generateQcNo());
            record.setQcType("INCOMING");
            record.setQcStaffId(qcStaffId);
            record.setSampleQuantity(sampleQuantity);
            record.setDefectQuantity(defectQuantity);
            record.setDefectDescription(qc.getDefectDescription());
            record.setQcResult(qcResult);
            record.setQcDate(LocalDateTime.now());
            record.setAttachmentUrl(qc.getAttachmentUrl());
            qcRecordMapper.insert(record);

            if (!QcResultEnum.PASS.getCode().equals(qcResult)) {
                allPass = false;
            }
        }

        document.setStatus(allPass ? InboundStatusEnum.QC_PASS.getCode() : InboundStatusEnum.QC_REJECT.getCode());
        inboundDocumentMapper.updateById(document);

        log.info("入库单质检完成，入库单号：{}，结果：{}，质检员ID：{}", document.getInboundNo(), allPass ? "全部通过" : "存在不合格", qcStaffId);
    }

    public boolean isAllQcPassed(Long inboundId) {
        List<InboundDetail> details = inboundDetailMapper.selectByInboundId(inboundId);
        return !details.isEmpty() && details.stream().allMatch(d ->
                QcResultEnum.PASS.getCode().equals(d.getQcResult())
        );
    }
}
