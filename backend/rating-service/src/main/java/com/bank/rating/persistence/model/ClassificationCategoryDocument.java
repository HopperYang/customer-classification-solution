package com.bank.rating.persistence.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.List;

@Document("classification_categories")
public class ClassificationCategoryDocument {

    @Id
    @JsonIgnore
    private String id;

    private String ratingInputSetCode;
    private String ratingInputFieldCode;
    private String ratingInputFieldChinese;
    private String ratingInputFieldEnglish;
    private List<RatingInputSegmentation> ratingInputSegmentations;
    private int validStatus;
    private String lastUpdateTime;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getRatingInputSetCode() {
        return ratingInputSetCode;
    }

    public void setRatingInputSetCode(String ratingInputSetCode) {
        this.ratingInputSetCode = ratingInputSetCode;
    }

    public String getRatingInputFieldCode() {
        return ratingInputFieldCode;
    }

    public void setRatingInputFieldCode(String ratingInputFieldCode) {
        this.ratingInputFieldCode = ratingInputFieldCode;
    }

    public String getRatingInputFieldChinese() {
        return ratingInputFieldChinese;
    }

    public void setRatingInputFieldChinese(String ratingInputFieldChinese) {
        this.ratingInputFieldChinese = ratingInputFieldChinese;
    }

    public String getRatingInputFieldEnglish() {
        return ratingInputFieldEnglish;
    }

    public void setRatingInputFieldEnglish(String ratingInputFieldEnglish) {
        this.ratingInputFieldEnglish = ratingInputFieldEnglish;
    }

    public List<RatingInputSegmentation> getRatingInputSegmentations() {
        return ratingInputSegmentations;
    }

    public void setRatingInputSegmentations(List<RatingInputSegmentation> ratingInputSegmentations) {
        this.ratingInputSegmentations = ratingInputSegmentations;
    }

    public int getValidStatus() {
        return validStatus;
    }

    public void setValidStatus(int validStatus) {
        this.validStatus = validStatus;
    }

    public String getLastUpdateTime() {
        return lastUpdateTime;
    }

    public void setLastUpdateTime(String lastUpdateTime) {
        this.lastUpdateTime = lastUpdateTime;
    }

    public static String compositeId(String setCode, String fieldCode) {
        return setCode + "_" + fieldCode;
    }
}
