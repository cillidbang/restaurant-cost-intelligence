package de.rci.documents.internal;

import de.rci.documents.review.AckInput;
import de.rci.documents.review.ApproveInput;
import de.rci.documents.review.DuplicateDecisionInput;
import de.rci.documents.review.HeaderInput;
import de.rci.documents.review.LineInput;
import de.rci.documents.review.NewIngredientInput;
import de.rci.documents.review.Review;
import de.rci.documents.review.ReviewView;
import de.rci.documents.review.SupplierChoiceInput;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/documents/{id}")
@Tag(name = "review")
class ReviewController {

    private final Review review;

    ReviewController(Review review) {
        this.review = review;
    }

    @GetMapping("/review")
    ReviewView getReview(@PathVariable long id) {
        return review.view(id);
    }

    @PutMapping("/draft/header")
    ReviewView updateHeader(@PathVariable long id, @Valid @RequestBody HeaderInput input) {
        return review.updateHeader(id, input);
    }

    @PostMapping("/draft/lines")
    ReviewView addLine(@PathVariable long id, @Valid @RequestBody LineInput input) {
        return review.addLine(id, input);
    }

    @PutMapping("/draft/lines/{lineId}")
    ReviewView updateLine(@PathVariable long id, @PathVariable long lineId, @Valid @RequestBody LineInput input) {
        return review.updateLine(id, lineId, input);
    }

    @DeleteMapping("/draft/lines/{lineId}")
    ReviewView deleteLine(@PathVariable long id, @PathVariable long lineId) {
        return review.deleteLine(id, lineId);
    }

    @PostMapping("/draft/acknowledgements")
    ReviewView acknowledgeFinding(@PathVariable long id, @Valid @RequestBody AckInput input) {
        return review.acknowledge(id, input);
    }

    @PostMapping("/draft/supplier")
    ReviewView chooseSupplier(@PathVariable long id, @RequestBody SupplierChoiceInput choice) {
        return review.chooseSupplier(id, choice);
    }

    @PostMapping("/draft/supplier/iban")
    ReviewView adoptIban(@PathVariable long id) {
        return review.adoptIban(id);
    }

    @PostMapping("/draft/ingredients")
    ReviewView createIngredientForLine(@PathVariable long id, @Valid @RequestBody NewIngredientInput input) {
        return review.createIngredient(id, input);
    }

    @PostMapping("/duplicate-decision")
    ReviewView decideDuplicate(@PathVariable long id, @Valid @RequestBody DuplicateDecisionInput input) {
        return review.decideDuplicate(id, input);
    }

    @PostMapping("/draft/accept-proposals")
    ReviewView acceptProposals(@PathVariable long id) {
        return review.acceptProposals(id);
    }

    @PostMapping("/approve")
    ReviewView approveDocument(@PathVariable long id, @RequestBody(required = false) ApproveInput input) {
        return review.approve(id, input);
    }

    @PostMapping("/reopen")
    ReviewView reopenDocument(@PathVariable long id) {
        return review.reopen(id);
    }

    @PostMapping("/reject")
    ReviewView rejectDocument(@PathVariable long id) {
        return review.reject(id);
    }

    @PostMapping("/reprocess")
    ReviewView reprocessDocument(@PathVariable long id) {
        return review.reprocess(id);
    }
}
