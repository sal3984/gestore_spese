package com.expense.management.domain.model

data class ReceiptScanResult(
    val amount: Double? = null,
    val description: String? = null,
    val date: String? = null,
    val rawText: String = "",
    /** Il riconoscimento del testo non e' riuscito: immagine illeggibile o OCR di Play Services non disponibile. */
    val recognitionFailed: Boolean = false,
) {
    val outcome: ReceiptScanOutcome
        get() = when {
            recognitionFailed -> ReceiptScanOutcome.RECOGNITION_FAILED
            rawText.isBlank() -> ReceiptScanOutcome.NO_TEXT
            amount == null && description == null && date == null -> ReceiptScanOutcome.NO_DATA
            else -> ReceiptScanOutcome.FOUND
        }
}

/** Esito della scansione, per dire all'utente cosa e' successo quando non ci sono dati da applicare. */
enum class ReceiptScanOutcome {
    RECOGNITION_FAILED,
    NO_TEXT,
    NO_DATA,
    FOUND,
}
