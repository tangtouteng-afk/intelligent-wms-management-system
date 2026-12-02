package com.wms.service;

import com.wms.common.PageResult;
import com.wms.dto.PickReturnRequest;
import com.wms.entity.PickApplication;
import com.wms.entity.PickDetail;
import com.wms.entity.PickDocument;

import java.util.List;

/**
 * 领料管理 Service 接口
 */
public interface PickService {

    /**
     * 创建领料申请
     */
    void createApplication(PickApplication application);

    /**
     * 提交领料申请
     */
    void submitApplication(
            Long applicationId
    );

    /**
     * 审批领料申请
     */
    void approveApplication(
            Long applicationId
    );

    /**
     * 驳回领料申请
     */
    void rejectApplication(
            Long applicationId,
            String remark
    );

    /**
     * 删除领料申请
     */
    void deleteApplication(
            Long applicationId
    );

    /**
     * 查询领料申请列表
     */
    PageResult<PickApplication> listApplications(
            PickApplication application,
            int page,
            int size
    );

    /**
     * 根据ID查询领料申请
     */
    PickApplication getApplicationById(
            Long applicationId
    );

    /**
     * 创建领料单
     */
    PickDocument createPickDocument(
            Long applicationId,
            Long storageId,
            Long operatorId
    );

    /**
     * 执行领料
     */
    void executePick(
            Long pickId,
            List<PickDetail> details,
            Long operatorId
    );

    /**
     * 校验领料
     */
    void checkPick(
            Long pickId,
            List<PickDetail> details
    );

    /**
     * 完成领料
     */
    void completePick(
            Long pickId,
            String signedBy
    );

    /**
     * 删除领料单
     */
    void deleteDocument(
            Long pickId
    );

    /**
     * 领料退料（冲销）
     */
    void returnPick(
            Long pickId,
            PickReturnRequest request,
            Long operatorId
    );

    /**
     * 查询领料单列表
     */
    PageResult<PickDocument> listDocuments(
            PickDocument pickDocument,
            int page,
            int size
    );

    /**
     * 根据ID查询领料单
     */
    PickDocument getDocumentById(
            Long pickId
    );

    /**
     * 根据领料单ID查询明细
     */
    List<PickDetail> getDetailsByPickId(
            Long pickId
    );
}
