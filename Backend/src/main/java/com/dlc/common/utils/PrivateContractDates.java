package com.dlc.common.utils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;

/** 私教合同按自然日生效，到期日全天有效；Date 仅用于既有 Mapper 边界。 */
public final class PrivateContractDates {
    private PrivateContractDates() { }

    // 阿里规约：使用 java.time 进行日期运算，不按毫秒数折算自然日。
    public static LocalDate date(Date value) {
        return Instant.ofEpochMilli(value.getTime()).atZone(ZoneId.systemDefault()).toLocalDate();
    }

    public static Date atStart(LocalDate day) {
        return Date.from(day.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    public static boolean expired(Date expireAt, LocalDate day) {
        return expireAt != null && date(expireAt).isBefore(day);
    }

    public static boolean expired(Date expireAt) {
        return expired(expireAt, LocalDate.now());
    }
}
