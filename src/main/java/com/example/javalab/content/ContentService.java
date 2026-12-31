package com.example.javalab.content;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;

/**
 * 读取 learning/content.json 中的知识地图与知识点内容。
 */
@Service
public class ContentService {

    private final JsonNode root;

    public ContentService(ObjectMapper mapper) throws IOException {
        try (InputStream in = new ClassPathResource("learning/content.json").getInputStream()) {
            this.root = mapper.readTree(in);
        }
    }

    public JsonNode phases() {
        return root.get("phases");
    }

    public JsonNode point(String id) {
        return root.path("points").get(id);
    }
}
