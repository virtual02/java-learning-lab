package com.example.javalab.content;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ContentController {

    private final ContentService contentService;

    public ContentController(ContentService contentService) {
        this.contentService = contentService;
    }

    @GetMapping("/catalog")
    public JsonNode catalog() {
        return contentService.phases();
    }

    @GetMapping("/point/{id}")
    public ResponseEntity<JsonNode> point(@PathVariable("id") String id) {
        JsonNode node = contentService.point(id);
        if (node == null || node.isMissingNode() || node.isNull()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(node);
    }
}
