package com.zshop.catalogmanagement.web;

import com.zshop.catalogmanagement.application.ItemNotFoundException;
import com.zshop.catalogmanagement.domain.InvalidStockAdjustmentException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

//handler interceptant uniquement les exceptions remontées / reçues par le contrôleur
@RestControllerAdvice(assignableTypes = ItemController.class)
public class ItemControllerExceptionHandler {

    @ExceptionHandler(ItemNotFoundException.class)
    public ProblemDetail handleItemNotFound(ItemNotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.NOT_FOUND, ex.getLocalizedMessage());
    }

    @ExceptionHandler(InvalidStockAdjustmentException.class)
    public ProblemDetail handleInvalidAdjustment(InvalidStockAdjustmentException exception) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLocking() {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, "The item was modified concurrently");
    }
}
