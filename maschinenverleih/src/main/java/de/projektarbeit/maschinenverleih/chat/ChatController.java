package de.projektarbeit.maschinenverleih.chat;

import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;

/**
 * Schnittstelle fuer das Chatfenster (chat.js). Nur fuer angemeldete Benutzer (SecurityConfig) und nur mit
 * CSRF-Token. Gehoert zur Weboberflaeche, nicht zur REST-API - deshalb nicht in der API-Dokumentation.
 * Wie oft und wie viel ein Benutzer schicken darf, begrenzt {@link ChatDrossel}.
 */
@Hidden
@RestController
@RequestMapping("/chat")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping(path = "/nachricht", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ChatAntwort nachricht(@Valid @RequestBody ChatAnfrage anfrage, Authentication anmeldung) {
        return chatService.beantworte(anfrage, ChatBenutzer.von(anmeldung));
    }
}
