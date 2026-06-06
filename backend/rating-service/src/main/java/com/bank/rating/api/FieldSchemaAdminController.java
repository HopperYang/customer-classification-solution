package com.bank.rating.api;

import com.bank.rating.domain.FieldSchema;
import com.bank.rating.service.FieldSchemaManagementService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/field-schemas")
public class FieldSchemaAdminController {

    private final FieldSchemaManagementService fieldSchemaManagementService;

    public FieldSchemaAdminController(FieldSchemaManagementService fieldSchemaManagementService) {
        this.fieldSchemaManagementService = fieldSchemaManagementService;
    }

    @GetMapping
    public List<FieldSchema> list() {
        return fieldSchemaManagementService.listFieldSchemas();
    }

    @GetMapping("/{fieldKey}")
    public FieldSchema get(@PathVariable String fieldKey) {
        try {
            return fieldSchemaManagementService.getFieldSchema(fieldKey);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage());
        }
    }

    @PostMapping
    public FieldSchema create(@RequestBody FieldSchema schema) {
        try {
            return fieldSchemaManagementService.createFieldSchema(schema);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }

    @PutMapping("/{fieldKey}")
    public FieldSchema update(@PathVariable String fieldKey, @RequestBody FieldSchema schema) {
        try {
            return fieldSchemaManagementService.updateFieldSchema(fieldKey, schema);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }

    @GetMapping("/meta/data-types")
    public Map<String, List<String>> dataTypeOperators() {
        return Map.of(
                "NUMBER", List.of("EQ", "NE", "GT", "GTE", "LT", "LTE", "BETWEEN"),
                "ENUM", List.of("EQ", "NE", "IN", "NOT_IN"),
                "BOOLEAN", List.of("EQ"),
                "STRING", List.of("EQ", "NE", "CONTAINS"));
    }
}
