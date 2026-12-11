package com.lighthouse.learning.dataset;

import java.util.List;

public record DatasetBatch(String datasetType, boolean initialLoad, List<DatasetRecord> records) {
}
