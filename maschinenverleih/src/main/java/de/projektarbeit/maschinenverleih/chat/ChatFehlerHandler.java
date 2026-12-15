package de.projektarbeit.maschinenverleih.chat;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

/**
 * Fehler des Hilfe-Assistenten als JSON (Problem Details, RFC 9457) mit einer deutschen Meldung in "detail",
 * die chat.js im Chatfenster anzeigt.
 */
@RestControllerAdvice(assignableTypes = ChatController.class)
class ChatFehlerHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> ungueltig(MethodArgumentNotValidException ex) {
        String meldung = ex.getBindingResult().getFieldErrors().stream()
                .filter(fehler -> "text".equals(fehler.getField()))
                .map(FieldError::getDefaultMessage)
                .findFirst()
                .orElse("Die Anfrage ist ungültig. Bitte laden Sie die Seite neu.");
        return antwort(HttpStatus.BAD_REQUEST, meldung);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ProblemDetail> unlesbar(HttpMessageNotReadableException ex) {
        return antwort(HttpStatus.BAD_REQUEST, "Die Anfrage ist ungültig. Bitte laden Sie die Seite neu.");
    }

    @ExceptionHandler(ChatDrossel.ChatGedrosseltException.class)
    ResponseEntity<ProblemDetail> gedrosselt(ChatDrossel.ChatGedrosseltException ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ChatDrossel.FENSTER_MS / 1000))
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS,
                        "Sie haben in kurzer Zeit sehr viele Nachrichten geschickt. Bitte warten Sie eine Minute."));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> status(ResponseStatusException ex) {
        return antwort(ex.getStatusCode(), ex.getReason() == null ? "Das hat leider nicht geklappt." : ex.getReason());
    }

    private static ResponseEntity<ProblemDetail> antwort(HttpStatusCode status, String meldung) {
        return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, meldung));
    }
}
