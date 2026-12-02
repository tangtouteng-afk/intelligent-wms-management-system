package com.wms.service.impl;

import com.wms.common.PageResult;
import com.wms.common.exception.BusinessException;
import com.wms.dto.SupplierRequest;
import com.wms.dto.SupplierResponse;
import com.wms.entity.Supplier;
import com.wms.mapper.SupplierMapper;
import com.wms.service.SupplierService;
import com.wms.util.IdGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Log4j2
@Service
@RequiredArgsConstructor
public class SupplierServiceImpl implements SupplierService {

    private final SupplierMapper supplierMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SupplierResponse create(SupplierRequest request) {
        if (request.getSupplierCode() == null || request.getSupplierCode().trim().isEmpty()) {
            request.setSupplierCode(IdGenerator.generateSupplierCode());
        } else {
            request.setSupplierCode(request.getSupplierCode().trim());
        }
        log.info("创建供应商，编码：{}", request.getSupplierCode());

        if (supplierMapper.selectByCode(request.getSupplierCode()) != null) {
            throw new BusinessException("供应商编码已存在");
        }

        Supplier entity = new Supplier();
        BeanUtils.copyProperties(request, entity);
        entity.setStatus(1);
        supplierMapper.insert(entity);

        SupplierResponse response = new SupplierResponse();
        BeanUtils.copyProperties(entity, response);
        return response;
    }

    @Override
    public SupplierResponse getById(Long id) {
        Supplier entity = supplierMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("供应商不存在");
        }
        SupplierResponse response = new SupplierResponse();
        BeanUtils.copyProperties(entity, response);
        return response;
    }

    @Override
    public SupplierResponse getByCode(String supplierCode) {
        Supplier entity = supplierMapper.selectByCode(supplierCode);
        if (entity == null) {
            throw new BusinessException("供应商不存在");
        }
        SupplierResponse response = new SupplierResponse();
        BeanUtils.copyProperties(entity, response);
        return response;
    }

    @Override
    public PageResult<SupplierResponse> page(Integer pageNum, Integer pageSize, String keyword) {
        int offset = (pageNum - 1) * pageSize;
        List<Supplier> list = supplierMapper.selectPage(offset, pageSize, keyword);
        Long total = supplierMapper.count(keyword);

        List<SupplierResponse> responses = list.stream().map(entity -> {
            SupplierResponse response = new SupplierResponse();
            BeanUtils.copyProperties(entity, response);
            return response;
        }).collect(Collectors.toList());

        return PageResult.of(total, responses, pageNum, pageSize);
    }

    @Override
    public List<SupplierResponse> listAll() {
        return supplierMapper.selectAll().stream().map(entity -> {
            SupplierResponse response = new SupplierResponse();
            BeanUtils.copyProperties(entity, response);
            return response;
        }).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean update(SupplierRequest request) {
        if (request.getSupplierId() == null) {
            throw new BusinessException("供应商ID不能为空");
        }

        Supplier entity = supplierMapper.selectById(request.getSupplierId());
        if (entity == null) {
            throw new BusinessException("供应商不存在");
        }

        BeanUtils.copyProperties(request, entity);
        return supplierMapper.update(entity) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean delete(Long id) {
        Supplier entity = supplierMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("供应商不存在");
        }
        return supplierMapper.deleteById(id) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteBatch(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException("请选择要删除的供应商");
        }
        return supplierMapper.deleteBatch(ids) > 0;
    }
}