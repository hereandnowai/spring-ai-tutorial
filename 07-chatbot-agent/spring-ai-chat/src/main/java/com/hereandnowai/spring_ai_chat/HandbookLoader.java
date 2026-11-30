package com.hereandnowai.spring_ai_chat;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.TextReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

// Runs once, when the app starts: read the handbook, cut it into chunks, store them in pgvector
@Component
public class HandbookLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(HandbookLoader.class);

    private final VectorStore vectorStore;
    private final Resource[] files;

    public HandbookLoader(VectorStore vectorStore,
                          @Value("classpath:docs/*.md") Resource[] files) {
        this.vectorStore = vectorStore;
        this.files = files;
    }

    @Override
    public void run(ApplicationArguments args) {
        // chunks of about 100 tokens (a token is a piece of a word)
        var splitter = TokenTextSplitter.builder().withChunkSize(100).build();
        int total = 0;
        for (Resource file : files) {
            List<Document> whole = new TextReader(file).get();  // 1. read
            List<Document> chunks = splitter.apply(whole);       // 2. split
            vectorStore.add(chunks);                             // 3. embed + store
            log.info("{}: {} chunks", file.getFilename(), chunks.size());
            total += chunks.size();
        }
        log.info("Stored {} chunks from {} files in pgvector", total, files.length);
    }
}
