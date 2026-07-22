package com.bank.rating.persistence.model;

public class EnumItemDocument {

    private String code;
    private String labelChinese;
    private String labelEnglish;
    private boolean enabled = true;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getLabelChinese() {
        return labelChinese;
    }

    public void setLabelChinese(String labelChinese) {
        this.labelChinese = labelChinese;
    }

    public String getLabelEnglish() {
        return labelEnglish;
    }

    public void setLabelEnglish(String labelEnglish) {
        this.labelEnglish = labelEnglish;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
