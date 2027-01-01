package com.rich.chester_app.backend

import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.Vacancy

class CvSelectionError(message: String) : IllegalArgumentException(message)

data class CvSelectionChoice(
    val cvId: String,
    val reason: String,
    val confidence: Double,
)

data class CvSelectionData(
    val filename: String,
    val cvId: String,
    val reason: String,
    val confidence: Double?,
)

class CvSelectionService(
    private val cvLibrary: CvLibraryService,
    private val repository: VacancyRepository,
) {
    fun resolveOrSelectCv(aiProvider: GroqProvider, vacancy: Vacancy): CvSelectionData {
        var selectedMetadata: CvMetadata? = null
        var selectedCvId = ""
        var selectedReason = ""
        var selectedConfidence: Double? = null

        if (vacancy.selectedCvId.isNotBlank() || vacancy.selectedCvFilename.isNotBlank()) {
            selectedMetadata = try {
                cvLibrary.resolveMetadata(vacancy)
            } catch (_: IllegalArgumentException) {
                null
            }
            if (selectedMetadata != null) {
                selectedCvId = selectedMetadata.cvId.ifBlank { vacancy.selectedCvId }
                selectedReason = vacancy.selectedCvReason
                selectedConfidence = vacancy.selectedCvConfidence
            }
        }

        if (selectedMetadata == null) {
            val allCvs = cvLibrary.listMetadata()
            val candidates = allCvs.filter { it.cvId.isNotBlank() }
            if (candidates.isNotEmpty()) {
                val selection = aiProvider.selectCv(
                    position = vacancy.position,
                    company = vacancy.company,
                    role = vacancy.role,
                    description = vacancy.description,
                    language = vacancy.language,
                    cvs = candidates,
                )
                val chosenId = selection.cvId
                if (chosenId.isNotEmpty()) {
                    selectedMetadata = cvLibrary.getMetadata(chosenId)
                    if (selectedMetadata != null) {
                        selectedCvId = chosenId
                        selectedReason = selection.reason
                        selectedConfidence = selection.confidence
                    }
                }
                if (selectedMetadata == null) {
                    selectedMetadata = cvLibrary.resolveMetadata(vacancy)
                    if (selectedMetadata != null) {
                        selectedCvId = selectedMetadata.cvId
                        selectedReason = "Automatic fallback by role and language; " +
                            "Groq did not select a CV."
                        selectedConfidence = null
                    }
                }
            }
            if (selectedMetadata != null) {
                repository.saveCvSelection(
                    vacancy.id,
                    cvId = selectedCvId.ifBlank { null },
                    cvFilename = selectedMetadata.filename,
                    reason = selectedReason,
                    confidence = selectedConfidence,
                )
            }
        }

        val metadata = selectedMetadata
            ?: throw CvSelectionError(
                "No CV is available for role '${vacancy.role}' and " +
                    "language '${vacancy.language}'. Import a CV before preparing " +
                    "the email.",
            )
        var cvFilename = metadata.filename
        if (cvFilename.isEmpty()) {
            cvFilename = cvLibrary.filenameForVacancy(
                vacancy,
                cvId = selectedCvId.ifBlank { null },
            )
        }
        return CvSelectionData(
            filename = cvFilename,
            cvId = selectedCvId.ifBlank { metadata.cvId },
            reason = selectedReason,
            confidence = selectedConfidence,
        )
    }
}
