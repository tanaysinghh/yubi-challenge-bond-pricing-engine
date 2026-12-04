package com.yubi.bondengine.api;

import com.yubi.bondengine.api.dto.ErrorDto;
import com.yubi.bondengine.api.dto.FieldErrorDto;
import com.yubi.bondengine.pricing.YieldNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import java.net.URI;
import java.util.List;

public final class ApiProblems {

    public static final String VALIDATION_ERROR = "validation-error";
    public static final String MALFORMED_REQUEST = "malformed-request";
    public static final String UNKNOWN_CONVENTION = "unknown-convention";
    public static final String INVALID_BOND_TERMS = "invalid-bond-terms";
    public static final String YIELD_NOT_FOUND = "yield-not-found";
    public static final String INTERNAL_ERROR = "internal-error";

    private ApiProblems() {
    }

    public static URI type(String slug) {
        return URI.create("/problems/" + slug);
    }

    public static ErrorDto classify(RuntimeException failure) {
        return switch (failure) {
            case RequestValidationException invalid -> new ErrorDto(type(VALIDATION_ERROR), "Request validation failed",
                    400, invalid.getMessage(), invalid.errors(), null, null, null);
            case UnknownConventionException unknown -> new ErrorDto(type(UNKNOWN_CONVENTION), "Unknown convention",
                    400, unknown.getMessage(), null, unknown.field(), unknown.value(), unknown.supported());
            case YieldNotFoundException notFound -> new ErrorDto(type(YIELD_NOT_FOUND), "No yield for this price",
                    422, notFound.getMessage(), null, null, null, null);
            case InvalidBondTermsException invalid -> new ErrorDto(type(INVALID_BOND_TERMS),
                    "Bond terms or settlement cannot be priced", 422, invalid.getMessage(), null, null, null, null);
            default -> new ErrorDto(type(INTERNAL_ERROR), "Internal error", 500,
                    "Unexpected " + failure.getClass().getSimpleName() + " while pricing", null, null, null, null);
        };
    }

    public static ProblemDetail toProblemDetail(ErrorDto error) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.valueOf(error.status()), error.detail());
        problem.setType(error.type());
        problem.setTitle(error.title());
        if (error.errors() != null && !error.errors().isEmpty()) {
            problem.setProperty("errors", error.errors());
        }
        if (error.field() != null) {
            problem.setProperty("field", error.field());
            problem.setProperty("value", error.value());
            problem.setProperty("supported", error.supported());
        }
        return problem;
    }

    public static ProblemDetail validation(List<FieldErrorDto> errors) {
        return toProblemDetail(classify(new RequestValidationException(errors)));
    }
}
