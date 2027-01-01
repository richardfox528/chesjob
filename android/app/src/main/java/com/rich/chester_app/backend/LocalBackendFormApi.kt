package com.rich.chester_app.backend

fun LocalBackendEngine.answerFormQuestion(
    question: String,
    options: List<String>,
    cvText: String,
    jobTitle: String,
    company: String,
    numeric: Boolean,
    multiSelect: Boolean,
): FormAnswerResult = formAnswer.answer(
    question = question,
    options = options,
    cvText = cvText,
    jobTitle = jobTitle,
    company = company,
    numeric = numeric,
    multiSelect = multiSelect,
)
