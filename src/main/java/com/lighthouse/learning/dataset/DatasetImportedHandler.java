package com.lighthouse.learning.dataset;

import com.lighthouse.learning.platform.messaging.EventEnvelope;
import com.lighthouse.learning.platform.messaging.EventHandler;
import com.lighthouse.learning.platform.messaging.UnhandledEventTypeException;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class DatasetImportedHandler implements EventHandler {

    private final Map<String, DatasetImporter> importers;
    private final JsonMapper mapper;

    public DatasetImportedHandler(List<DatasetImporter> importers, JsonMapper mapper) {
        this.importers = importers.stream().collect(Collectors.toMap(DatasetImporter::datasetType, Function.identity()));
        this.mapper = mapper;
    }

    @Override
    public String eventType() {
        return "compliance.dataset.imported";
    }

    @Override
    public void handle(EventEnvelope envelope) {
        DatasetBatch batch = mapper.treeToValue(envelope.payload(), DatasetBatch.class);
        DatasetImporter importer = importers.get(batch.datasetType());
        if (importer == null) {
            throw new UnhandledEventTypeException("No importer for dataset type " + batch.datasetType());
        }
        importer.apply(batch);
    }
}
