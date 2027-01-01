package com.rich.chester_app.backend

import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.SearchJob
import java.text.Normalizer
import java.util.Locale

val ROLE_ID_PATTERN = Regex("^[a-z][a-z0-9-]{1,39}$")

fun normalizeRoleText(value: String): String {
    val decomposed = Normalizer.normalize(value.trim().lowercase(Locale.ROOT), Normalizer.Form.NFKD)
    val ascii = decomposed.replace(Regex("\\p{M}+"), "")
    return ascii.replace(Regex("[^a-z0-9]+"), " ").trim()
}

fun slugifyRole(value: String): String {
    val text = normalizeRoleText(value)
    if (text.isEmpty()) return ""
    var slug = text.replace(Regex("[^a-z0-9]+"), "-").trim('-')
    slug = slug.replace(Regex("-{2,}"), "-")
    return slug.take(40).trimEnd('-')
}

fun RoleDefinition.matches(value: String): Boolean {
    val key = normalizeRoleText(value)
    if (key.isEmpty()) return false
    val candidates = buildSet {
        add(id)
        add(displayNameEs)
        add(displayNameEn)
        add(profession)
        add(searchQuery)
        addAll(aliases)
    }
    return candidates.any { normalizeRoleText(it) == key }
}

fun RoleDefinition.allTerms(): List<String> = listOf(searchQuery).asSequence().plus(keywords).plus(aliases)
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .distinct().toList()

private fun role(
    id: String,
    es: String,
    en: String,
    profession: String,
    category: String,
    query: String,
    keywords: List<String>,
    aliases: List<String>,
) = RoleDefinition(
    id = id,
    displayNameEs = es,
    displayNameEn = en,
    profession = profession,
    category = category,
    searchQuery = query,
    keywords = keywords,
    aliases = aliases,
    custom = false,
)

val PREDEFINED_ROLES: List<RoleDefinition> = listOf(
    role(
        "fullstack", "Full stack", "Full stack", "Full stack software development",
        "technology", "full stack developer",
        listOf("full stack", "fullstack", "full-stack", "software engineer", "web application developer"),
        listOf("full-stack", "full stack developer"),
    ),
    role(
        "backend", "Backend", "Backend", "Backend software development",
        "technology", "backend developer",
        listOf(
            "backend", "back end", "back-end", "server side", "python developer",
            "django developer", "api developer", "node developer",
        ),
        listOf("back-end", "backend developer"),
    ),
    role(
        "web-frontend", "Frontend", "Frontend", "Frontend web development",
        "technology", "frontend developer",
        listOf(
            "frontend", "front end", "front-end", "react developer", "vue developer",
            "angular developer", "web developer",
        ),
        listOf("frontend", "web", "front-end", "frontend developer"),
    ),
    role(
        "data-analyst", "Análisis de datos", "Data analyst", "Data analysis",
        "data", "data analyst",
        listOf(
            "data analyst", "data analytics", "data scientist", "business intelligence",
            "bi analyst", "sql analyst",
        ),
        listOf("data", "data-analyst", "data analyst"),
    ),
    role(
        "software-dev", "Desarrollo de software", "Software developer", "Software development",
        "technology", "software developer",
        listOf("software developer", "software engineer", "software development", "application developer"),
        listOf("software", "software developer", "software engineer"),
    ),
    role(
        "devops", "DevOps", "DevOps", "DevOps and infrastructure engineering",
        "technology", "devops engineer",
        listOf("devops", "sre", "site reliability", "kubernetes", "terraform", "ci cd"),
        listOf("devops engineer", "sre"),
    ),
    role(
        "mobile-developer", "Desarrollo móvil", "Mobile developer", "Mobile application development",
        "technology", "mobile developer",
        listOf("android developer", "ios developer", "mobile developer", "kotlin", "swift", "flutter"),
        listOf("android developer", "ios developer", "mobile"),
    ),
    role(
        "qa-engineer", "Aseguramiento de calidad", "QA engineer", "Quality assurance engineering",
        "technology", "qa engineer",
        listOf("qa engineer", "quality assurance", "test automation", "software tester", "qa analyst"),
        listOf("qa", "tester", "quality assurance"),
    ),
    role(
        "cybersecurity-analyst", "Ciberseguridad", "Cybersecurity analyst", "Cybersecurity analysis",
        "technology", "cybersecurity analyst",
        listOf(
            "cybersecurity", "security analyst", "information security", "soc analyst",
            "penetration tester",
        ),
        listOf("cybersecurity", "security analyst", "information security"),
    ),
    role(
        "cloud-engineer", "Ingeniería cloud", "Cloud engineer", "Cloud infrastructure engineering",
        "technology", "cloud engineer",
        listOf(
            "cloud engineer", "aws", "azure", "google cloud", "cloud architect",
            "cloud infrastructure",
        ),
        listOf("cloud", "cloud architect", "cloud administrator"),
    ),
    role(
        "data-engineer", "Ingeniería de datos", "Data engineer", "Data engineering",
        "data", "data engineer",
        listOf(
            "data engineer", "etl developer", "data warehouse", "pipeline engineer",
            "analytics engineer",
        ),
        listOf("data engineering"),
    ),
    role(
        "machine-learning-engineer", "Machine learning", "Machine learning engineer",
        "Machine learning engineering", "data", "machine learning engineer",
        listOf("machine learning engineer", "ml engineer", "ai engineer", "deep learning", "data scientist"),
        listOf("ml engineer", "ai engineer", "machine learning"),
    ),
    role(
        "ux-ui-designer", "Diseño UX/UI", "UX/UI designer",
        "User experience and interface design", "design", "ux ui designer",
        listOf("ux designer", "ui designer", "ux ui", "product designer", "interaction designer"),
        listOf("ux designer", "ui designer", "product designer"),
    ),
    role(
        "product-manager", "Gerencia de producto", "Product manager", "Product management",
        "business", "product manager",
        listOf("product manager", "product owner", "product analyst", "product lead"),
        listOf("product owner", "product lead"),
    ),
    role(
        "sales-representative", "Ventas", "Sales representative",
        "Sales and business development", "business", "sales representative",
        listOf(
            "sales representative", "sales agent", "account executive",
            "business development", "sales executive",
        ),
        listOf("sales", "sales agent", "account executive"),
    ),
    role(
        "marketing-specialist", "Marketing", "Marketing specialist", "Marketing",
        "business", "marketing specialist",
        listOf(
            "marketing specialist", "digital marketing", "marketing coordinator",
            "seo specialist", "social media marketing",
        ),
        listOf("marketing", "digital marketing", "seo specialist"),
    ),
    role(
        "customer-support", "Atención al cliente", "Customer support",
        "Customer service and support", "business", "customer support representative",
        listOf(
            "customer support", "customer service", "help desk", "call center",
            "customer success", "support agent",
        ),
        listOf("customer service", "support agent", "help desk"),
    ),
    role(
        "accountant", "Contabilidad", "Accountant", "Accounting", "finance", "accountant",
        listOf(
            "accountant", "accounting assistant", "bookkeeper", "accounts payable",
            "accounts receivable", "contador",
        ),
        listOf("accounting", "bookkeeper", "contador"),
    ),
    role(
        "financial-analyst", "Análisis financiero", "Financial analyst", "Financial analysis",
        "finance", "financial analyst",
        listOf(
            "financial analyst", "finance analyst", "financial planning",
            "fp a analyst", "credit analyst",
        ),
        listOf("finance", "financial analysis"),
    ),
    role(
        "administrative-assistant", "Asistencia administrativa", "Administrative assistant",
        "Administrative support", "administration", "administrative assistant",
        listOf(
            "administrative assistant", "administrative support", "office assistant",
            "data entry clerk", "secretary",
        ),
        listOf("administrative", "office assistant", "secretary"),
    ),
    role(
        "human-resources", "Recursos humanos", "Human resources",
        "Human resources management", "administration", "human resources specialist",
        listOf(
            "human resources", "hr specialist", "recruiter", "talent acquisition",
            "hr coordinator",
        ),
        listOf("hr", "recruiter", "talent acquisition"),
    ),
    role(
        "teacher", "Docencia", "Teacher", "Teaching and education", "education", "teacher",
        listOf("teacher", "professor", "tutor", "instructor", "educator", "docente"),
        listOf("professor", "tutor", "instructor", "docente"),
    ),
    role(
        "nurse", "Enfermería", "Nurse", "Nursing and patient care", "healthcare", "nurse",
        listOf("nurse", "registered nurse", "nursing assistant", "patient care", "enfermero"),
        listOf("nursing", "registered nurse", "enfermero"),
    ),
    role(
        "graphic-designer", "Diseño gráfico", "Graphic designer", "Graphic design",
        "design", "graphic designer",
        listOf("graphic designer", "visual designer", "brand designer", "illustrator", "diseñador gráfico"),
        listOf("designer", "visual designer", "brand designer"),
    ),
    role(
        "content-writer", "Redacción de contenido", "Content writer",
        "Content writing and copywriting", "creative", "content writer",
        listOf("content writer", "copywriter", "technical writer", "content creator", "editor"),
        listOf("copywriter", "writer", "technical writer"),
    ),
    role(
        "logistics-coordinator", "Logística", "Logistics coordinator",
        "Logistics and supply chain", "operations", "logistics coordinator",
        listOf(
            "logistics coordinator", "supply chain", "warehouse supervisor",
            "transport coordinator", "inventory analyst",
        ),
        listOf("logistics", "supply chain", "warehouse"),
    ),
    role(
        "legal-assistant", "Asistencia legal", "Legal assistant", "Legal support",
        "legal", "legal assistant",
        listOf("legal assistant", "paralegal", "legal secretary", "law clerk", "abogado"),
        listOf("paralegal", "legal secretary", "legal"),
    ),
    role(
        "operations-manager", "Gerencia de operaciones", "Operations manager",
        "Operations management", "operations", "operations manager",
        listOf(
            "operations manager", "operations coordinator", "business operations",
            "project coordinator",
        ),
        listOf("operations", "operations coordinator"),
    ),
)

private val predefinedMap: Map<String, RoleDefinition> = PREDEFINED_ROLES.associateBy { it.id }

private val aliasMap: Map<String, String> by lazy {
    val map = mutableMapOf<String, String>()
    PREDEFINED_ROLES.forEach { role ->
        val candidates = listOf(role.id, role.displayNameEs, role.displayNameEn) + role.aliases
        candidates.forEach { candidate ->
            val key = normalizeRoleText(candidate)
            if (key.isNotEmpty()) map[key] = role.id
        }
    }
    map
}

fun resolvePredefinedRole(value: String): RoleDefinition? =
    predefinedMap[normalizeRoleId(value)]

fun normalizeRoleId(value: String): String {
    val key = normalizeRoleText(value)
    if (key.isEmpty()) return ""
    aliasMap[key]?.let { return it }
    val slug = slugifyRole(value)
    return if (ROLE_ID_PATTERN.matches(slug)) slug else ""
}

/**
 * Ranks roles by how well they match a listing's title, tags, and description.
 * Only roles with a positive match score are returned, best match first.
 */
internal fun rankRolesForJob(
    job: SearchJob,
    roles: List<RoleDefinition>,
): List<RoleDefinition> {
    val title = normalizeSearchText(job.title)
    val tags = normalizeSearchText(job.tags.joinToString(" "))
    val description = normalizeSearchText(job.description)
    val allText = "$title $tags $description"
    if (allText.isBlank()) return emptyList()
    return roles.mapNotNull { role ->
        var score = 0
        for (term in role.allTerms()) {
            val normalizedTerm = normalizeSearchText(term)
            if (normalizedTerm.isEmpty()) continue
            val termScore = when (normalizedTerm) {
                in title -> 100
                in tags -> 80
                in allText -> 50
                else -> 0
            }
            if (termScore > score) score = termScore
        }
        if (score > 0) role to score else null
    }
        .sortedByDescending { it.second }
        .map { it.first }
}
