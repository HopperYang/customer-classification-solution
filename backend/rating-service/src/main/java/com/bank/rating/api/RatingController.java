package com.bank.rating.api;

import com.bank.rating.api.dto.RatingRequest;
import com.bank.rating.api.dto.RatingResponse;
import com.bank.rating.service.RatingService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/rating")
public class RatingController {

    private final RatingService ratingService;

    public RatingController(RatingService ratingService) {
        this.ratingService = ratingService;
    }

    @PostMapping("/evaluate")
    public ResponseEntity<RatingResponse> evaluate(@Valid @RequestBody RatingRequest request) {
        return ResponseEntity.ok(ratingService.evaluate(request, true));
    }

    @PostMapping("/preview")
    public ResponseEntity<RatingResponse> preview(@Valid @RequestBody RatingRequest request) {
        return ResponseEntity.ok(ratingService.evaluate(request, false));
    }
}
