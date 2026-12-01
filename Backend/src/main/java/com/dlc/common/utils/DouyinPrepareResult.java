package com.dlc.common.utils;

import java.math.BigDecimal;

/**
 * 抖音验券准备结果
 */
public class DouyinPrepareResult {

    private String verifyToken;
    private String encryptedCode;
    private String skuId;
    private String productId;
    /** 用户实付金额（元，由平台 pay_amount 分转换） */
    private BigDecimal payAmount;
    /** 平台原价（元，由平台 original_amount 分转换） */
    private BigDecimal originalAmount;
    /** 平台团购商品名称（sku.title） */
    private String skuTitle;

    public String getVerifyToken() {
        return verifyToken;
    }

    public void setVerifyToken(String verifyToken) {
        this.verifyToken = verifyToken;
    }

    public String getEncryptedCode() {
        return encryptedCode;
    }

    public void setEncryptedCode(String encryptedCode) {
        this.encryptedCode = encryptedCode;
    }

    public String getSkuId() {
        return skuId;
    }

    public void setSkuId(String skuId) {
        this.skuId = skuId;
    }

    public String getProductId() {
        return productId;
    }

    public void setProductId(String productId) {
        this.productId = productId;
    }

    public BigDecimal getPayAmount() {
        return payAmount;
    }

    public void setPayAmount(BigDecimal payAmount) {
        this.payAmount = payAmount;
    }

    public BigDecimal getOriginalAmount() {
        return originalAmount;
    }

    public void setOriginalAmount(BigDecimal originalAmount) {
        this.originalAmount = originalAmount;
    }

    public String getSkuTitle() {
        return skuTitle;
    }

    public void setSkuTitle(String skuTitle) {
        this.skuTitle = skuTitle;
    }
}
