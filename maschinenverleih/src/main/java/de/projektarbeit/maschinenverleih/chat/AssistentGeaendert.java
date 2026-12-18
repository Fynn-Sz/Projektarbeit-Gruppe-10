package de.projektarbeit.maschinenverleih.chat;

/**
 * Ereignis: Fragen, Begriffe oder Hinweise des Hilfe-Assistenten wurden gespeichert. Die Kataloge verwerfen
 * daraufhin ihren Zwischenspeicher - erst nach dem Commit, damit nie ein halber Stand geladen wird.
 */
public record AssistentGeaendert() {
}
