package com.bx.implatform.enums;

import lombok.AllArgsConstructor;

@AllArgsConstructor
public enum PrivateMessageOutboxStatus {


    PENDING(0, "等待处理"),

    PROCESSING(1, "正在处理"),

    RETRY(2, "等待重试"),

    DONE(3, "处理完成"),

    DEAD(4, "超过重试上限，终止自动处理");

    private final Integer code;

    private final String desc;


    public Integer code() {
        return this.code;
    }
    public String desc() {
        return this.desc;
    }

    public static PrivateMessageOutboxStatus fromCode(Integer code) {
        if (code == null) {
            throw new IllegalArgumentException("Outbox 状态编码不能为 null");
        }
        switch (code) {
            case 0:
                return PENDING;
            case 1:
                return PROCESSING;
            case 2:
                return RETRY;
            case 3:
                return DONE;
            case 4:
                return DEAD;
            default:
                throw new IllegalArgumentException("未知的 Outbox 状态编码: " + code);
        }
    }
}
