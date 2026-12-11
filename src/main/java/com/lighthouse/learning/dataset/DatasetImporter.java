package com.lighthouse.learning.dataset;

public interface DatasetImporter {

    String datasetType();

    void apply(DatasetBatch batch);
}
