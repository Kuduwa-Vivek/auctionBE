package com.apptware.auction.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.security.Principal;
import java.util.List;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    private final SimpMessagingTemplate messagingTemplate;

    public GlobalExceptionHandler(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusiness(BusinessException exception) {
        return ResponseEntity.status(exception.errorCode().status())
                .body(ApiResponse.fail(exception.errorCode(), exception.getMessage(), List.of()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException exception) {
        List<String> details = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .toList();
        return ResponseEntity.badRequest()
                .body(ApiResponse.fail(ErrorCode.VALIDATION_ERROR, "Request validation failed.", details));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnreadable() {
        return ResponseEntity.badRequest()
                .body(ApiResponse.fail(ErrorCode.VALIDATION_ERROR, "Request body is invalid.", List.of()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleUploadSize() {
        return ResponseEntity.badRequest()
                .body(ApiResponse.fail(ErrorCode.FILE_REJECTED, "Image must be 5 MB or smaller.", List.of()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleDenied() {
        return ResponseEntity.status(ErrorCode.FORBIDDEN.status())
                .body(ApiResponse.fail(ErrorCode.FORBIDDEN, "You do not have permission to perform this action.", List.of()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception exception) {
        log.error("Unhandled request failure", exception);
        return ResponseEntity.status(ErrorCode.INTERNAL_ERROR.status())
                .body(ApiResponse.fail(ErrorCode.INTERNAL_ERROR, "The request could not be completed.", List.of()));
    }

    @MessageExceptionHandler(BusinessException.class)
    public void handleSocketBusiness(BusinessException exception, Principal principal) {
        notifySocket(principal, exception.errorCode(), exception.getMessage());
    }

    @MessageExceptionHandler(Exception.class)
    public void handleSocketUnexpected(Exception exception, Principal principal) {
        log.error("Unhandled websocket failure", exception);
        notifySocket(principal, ErrorCode.INTERNAL_ERROR, "The bid could not be completed.");
    }

    private void notifySocket(Principal principal, ErrorCode code, String message) {
        if (principal == null) {
            return;
        }
        messagingTemplate.convertAndSendToUser(principal.getName(), "/queue/bid-result",
                new SocketError(code.name(), message));
    }

    public record SocketError(String event, String reasonCode, String message) {
        public SocketError(String reasonCode, String message) {
            this("BID_REJECTED", reasonCode, message);
        }
    }
}
