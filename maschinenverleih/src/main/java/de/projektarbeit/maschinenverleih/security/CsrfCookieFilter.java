package de.projektarbeit.maschinenverleih.security;

import java.io.IOException;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Spring Security erzeugt das CSRF-Token erst, wenn eine Seite es braucht (z. B. ein Formular).
 * Die Swagger-Oberflaeche liest das Token aber aus dem Cookie XSRF-TOKEN - deshalb wird es hier
 * bei jeder Anfrage geladen, damit das Cookie immer vorhanden ist.
 */
public class CsrfCookieFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getAttribute(CsrfToken.class.getName()) instanceof CsrfToken token) {
            token.getToken();
        }
        chain.doFilter(request, response);
    }
}
