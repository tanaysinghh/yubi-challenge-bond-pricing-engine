package com.yubi.bondengine.api;

import com.yubi.bondengine.api.dto.BatchItemDto;
import com.yubi.bondengine.api.dto.BatchItemResultDto;
import com.yubi.bondengine.api.dto.BatchResponseDto;
import com.yubi.bondengine.api.dto.FieldErrorDto;
import com.yubi.bondengine.api.dto.PricingResponseDto;
import com.yubi.bondengine.batch.BatchOutcome;
import com.yubi.bondengine.batch.BatchPricingEngine;
import com.yubi.bondengine.batch.BatchRun;
import com.yubi.bondengine.batch.PricingRequest;
import com.yubi.bondengine.batch.RequestPricer;
import com.yubi.bondengine.domain.PricingResult;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

public final class PricingService {

    private final Validator validator;
    private final RequestMapper requests;
    private final ResponseMapper responses;
    private final RequestPricer pricer;
    private final BatchPricingEngine engine;

    public PricingService(Validator validator, RequestMapper requests, ResponseMapper responses,
                          RequestPricer pricer, BatchPricingEngine engine) {
        this.validator = Objects.requireNonNull(validator, "validator");
        this.requests = Objects.requireNonNull(requests, "requests");
        this.responses = Objects.requireNonNull(responses, "responses");
        this.pricer = Objects.requireNonNull(pricer, "pricer");
        this.engine = Objects.requireNonNull(engine, "engine");
    }

    public PricingResponseDto price(BatchItemDto item, boolean includeCashFlows) {
        validate(item);
        PricingRequest request = requests.toRequest(item);
        PricingResult result;
        try {
            result = pricer.price(request);
        } catch (IllegalArgumentException invalid) {
            throw new InvalidBondTermsException(invalid.getMessage(), invalid);
        }
        return responses.toResponse(request.bond(), result, includeCashFlows);
    }

    public BatchRun<PricingResponseDto> run(List<BatchItemDto> items) {
        return engine.parallel(items, item -> price(item, false));
    }

    public <I> BatchRun<PricingResponseDto> run(List<I> inputs, Function<? super I, BatchItemDto> toItem) {
        return engine.parallel(inputs, input -> price(toItem.apply(input), false));
    }

    public BatchResponseDto batch(List<BatchItemDto> items) {
        BatchRun<PricingResponseDto> run = run(items);
        List<BatchItemResultDto> results = run.outcomes().stream()
                .map(outcome -> toResult(outcome, items.get(outcome.index())))
                .toList();
        return new BatchResponseDto(run.count(), run.succeeded(), run.failed(),
                TimeUnit.NANOSECONDS.toMillis(run.wallNanos()), results);
    }

    public static BatchItemResultDto toResult(BatchOutcome<PricingResponseDto> outcome, BatchItemDto item) {
        String id = item == null ? null : item.id();
        return outcome.succeeded()
                ? new BatchItemResultDto(outcome.index(), id, BatchItemResultDto.Status.OK, outcome.value(), null)
                : new BatchItemResultDto(outcome.index(), id, BatchItemResultDto.Status.ERROR, null,
                        ApiProblems.classify(outcome.error()));
    }

    private void validate(BatchItemDto item) {
        if (item == null) {
            throw new RequestValidationException("item", "must not be null");
        }
        Set<ConstraintViolation<BatchItemDto>> violations = validator.validate(item);
        if (!violations.isEmpty()) {
            throw new RequestValidationException(violations.stream()
                    .map(violation -> new FieldErrorDto(violation.getPropertyPath().toString(), violation.getMessage()))
                    .sorted(Comparator.comparing(FieldErrorDto::field).thenComparing(FieldErrorDto::message))
                    .toList());
        }
    }
}
