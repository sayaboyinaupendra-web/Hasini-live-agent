package com.example.ai

import com.example.model.CommandSource
import com.example.model.VoiceLanguage
import java.util.Locale

/**
 * Stages of Hasini's 5-step Autonomous Multi-Step Agent Execution Loop:
 * Plan -> Gather & Open -> Execute -> Human-in-the-Loop Approval -> Final Output.
 */
enum class AgentLoopStage(val stepNumber: Int, val label: String) {
    PLAN(1, "Plan"),
    GATHER_AND_OPEN(2, "Gather & Open"),
    EXECUTE(3, "Execute"),
    APPROVAL_CHECKPOINT(4, "Ask Approval"),
    FINAL_OUTPUT(5, "Final Output")
}

data class AgentLoopStep(
    val stage: AgentLoopStage,
    val title: String,
    val detail: String,
    val status: String = "done" // "done" | "awaiting_approval" | "ready" | "skipped"
)

data class AutonomousGoalResult(
    val goal: String,
    val workflowKind: WorkflowPromptTemplates.WorkflowKind?,
    val steps: List<AgentLoopStep>,
    val finalOutput: String,
    val spokenPlanAnnouncement: String,
    val spokenFinalSummary: String,
    val requiresApproval: Boolean,
    val approvalPrompt: String,
    val officialPortalLabel: String?,
    val officialPortalUrl: String?,
    val source: CommandSource,
    val modelUsed: String
)

/**
 * Modular Autonomous Agent Loop coordinating complex Telugu, Tanglish, and English tasks:
 * 1) Plan  2) Gather & Open  3) Execute (safe drafting/sorting/timelines/annexures)
 * 4) Human-in-the-Loop Approval Checkpoint  5) Copy/Share/CSV-Export-Ready Final Output.
 *
 * Strictly never auto-sends emails, auto-submits complaints, deletes files, or initiates payments.
 */
object AutonomousAgentLoop {

    /**
     * Returns true when a user explicitly asks for multi-step execution
     * (e.g., "ee pani chey", "plan chesi complete chey", "step by step")
     * or triggers any legal, evidence, complaint, or structured multi-stage workflow.
     */
    fun detectMultiStepGoal(rawInput: String): Boolean {
        val lower = rawInput.trim().lowercase(Locale.ROOT)
        if (lower.length < 4) return false

        val multiStepCues = listOf(
            "ee pani chey", "ee pani cheyi", "ee pani cheyandi",
            "plan chesi complete chey", "plan chesi chey", "plan and execute",
            "plan and complete", "step by step", "full plan", "complete this task",
            "autonomous", "do this task", "handle this completely",
            "mottham ready chey", "motham ready chey", "full ready chey",
            "ఈ పని చేయి", "ఈ పని చేయండి", "ప్లాన్ చేసి పూర్తి చేయి", "ప్లాన్ చేసి చేయి",
            "దశలవారీగా", "మొత్తం సిద్ధం చేయి", "పూర్తి ప్లాన్"
        )
        if (multiStepCues.any { lower.contains(it) }) return true

        val workflow = WorkflowPromptTemplates.detectWorkflow(rawInput)
        return workflow != null && workflow.isStructured
    }

    /**
     * Returns the verified official portal (label to URL) associated with a workflow, if any.
     */
    fun resolveOfficialPortal(kind: WorkflowPromptTemplates.WorkflowKind?): Pair<String, String>? =
        when (kind) {
            WorkflowPromptTemplates.WorkflowKind.CYBERCRIME_COMPLAINT ->
                "Cybercrime Portal (1930)" to "https://cybercrime.gov.in"
            WorkflowPromptTemplates.WorkflowKind.BANKING_COMPLAINT ->
                "RBI CMS Ombudsman" to "https://cms.rbi.org.in"
            WorkflowPromptTemplates.WorkflowKind.CONSUMER_COURT_DRAFT,
            WorkflowPromptTemplates.WorkflowKind.CONSUMER_COMPLAINT ->
                "e-Daakhil Consumer Portal" to "https://edaakhil.nic.in"
            WorkflowPromptTemplates.WorkflowKind.RTI_APPLICATION ->
                "RTI Online Portal" to "https://rtionline.gov.in"
            WorkflowPromptTemplates.WorkflowKind.GOVT_COMPLAINT_GUIDE ->
                "CPGRAMS Grievance Portal" to "https://pgportal.gov.in"
            WorkflowPromptTemplates.WorkflowKind.GMAIL_SEARCH,
            WorkflowPromptTemplates.WorkflowKind.GMAIL_READ_SUMMARIZE,
            WorkflowPromptTemplates.WorkflowKind.GMAIL_URGENT_DETECT,
            WorkflowPromptTemplates.WorkflowKind.GMAIL_DRAFT_REPLY ->
                "Gmail Inbox" to "https://mail.google.com/mail/u/0/#inbox"
            else -> null
        }

    fun requiresHumanApproval(
        goal: String,
        kind: WorkflowPromptTemplates.WorkflowKind?
    ): Boolean {
        if (kind?.requiresApprovalReminder == true) return true
        val lower = goal.lowercase(Locale.ROOT)
        return listOf(
            "send", "submit", "file complaint", "delete", "pay", "payment",
            "email", "mail", "transfer", "ombudsman", "court", "police", "cybercrime",
            "పంపు", "సబ్మిట్", "డిలీట్", "చెల్లించు", "ఫిర్యాదు", "కోర్టు", "పోలీస్"
        ).any { lower.contains(it) }
    }

    fun buildSteps(
        goal: String,
        workflowKind: WorkflowPromptTemplates.WorkflowKind?,
        language: VoiceLanguage,
        officialPortal: Pair<String, String>?,
        needsApproval: Boolean
    ): List<AgentLoopStep> {
        val taskLabel = workflowKind?.label ?: goal.take(48)
        val gatherDetail = if (officialPortal != null) {
            "Prepared ${officialPortal.first} (${officialPortal.second}) + analyzed provided inputs."
        } else {
            "Collected user goal, saved context, and provided text/chat/audio/PDF inputs."
        }
        val executeDetail = when (workflowKind) {
            WorkflowPromptTemplates.WorkflowKind.EVIDENCE_ANNEXURES_ORGANIZER ->
                "Extracted key facts, sorted chronologically by date, built timeline & numbered Annexure-A/B/C index."
            WorkflowPromptTemplates.WorkflowKind.CYBERCRIME_COMPLAINT ->
                "Drafted formal Cybercrime (1930 / portal) complaint with UTR, suspect details & evidence summary."
            WorkflowPromptTemplates.WorkflowKind.BANKING_COMPLAINT ->
                "Drafted formal Bank & RBI Integrated Ombudsman escalation letter with placeholders & checklist."
            WorkflowPromptTemplates.WorkflowKind.AGENT_BROKER_COMPLAINT ->
                "Drafted formal complaint against agent/broker covering misrepresentation, commission dispute & refund claim."
            WorkflowPromptTemplates.WorkflowKind.CONSUMER_COURT_DRAFT ->
                "Drafted District/State Consumer Commission complaint with Cause of Action, Limitation, Relief & Verification."
            else ->
                "Completed safe drafting, structuring, and formatting for $taskLabel."
        }
        val approvalDetail = if (needsApproval) {
            buildApprovalPrompt(taskLabel, language)
        } else {
            "No external send/submit/delete/payment action triggered."
        }

        return listOf(
            AgentLoopStep(
                stage = AgentLoopStage.PLAN,
                title = "1. Plan",
                detail = "Mapped 5-step execution plan for $taskLabel.",
                status = "done"
            ),
            AgentLoopStep(
                stage = AgentLoopStage.GATHER_AND_OPEN,
                title = "2. Gather & Open",
                detail = gatherDetail,
                status = "done"
            ),
            AgentLoopStep(
                stage = AgentLoopStage.EXECUTE,
                title = "3. Execute",
                detail = executeDetail,
                status = "done"
            ),
            AgentLoopStep(
                stage = AgentLoopStage.APPROVAL_CHECKPOINT,
                title = "4. Ask Approval",
                detail = approvalDetail,
                status = if (needsApproval) "awaiting_approval" else "skipped"
            ),
            AgentLoopStep(
                stage = AgentLoopStage.FINAL_OUTPUT,
                title = "5. Final Output",
                detail = "Delivered copy/share/CSV-export-ready result on screen.",
                status = "ready"
            )
        )
    }

    fun buildSpokenPlanAnnouncement(
        workflowLabel: String,
        language: VoiceLanguage
    ): String = when (language) {
        VoiceLanguage.TELUGU -> "సరే మామ, $workflowLabel కోసం 5-దశల ప్లాన్ సిద్ధం చేసి అమలు చేస్తున్నాను."
        VoiceLanguage.ENGLISH -> "Sare mama, building and running a 5-step plan for $workflowLabel."
    }

    fun buildSpokenFinalSummary(
        workflowLabel: String,
        needsApproval: Boolean,
        language: VoiceLanguage
    ): String = when (language) {
        VoiceLanguage.TELUGU -> if (needsApproval) {
            "సరే మామ, మీ $workflowLabel డ్రాఫ్ట్ సిద్ధంగా ఉంది. పంపడం లేదా సబ్మిట్ చేసే ముందు స్క్రీన్‌పై చూసి మీ అనుమతి ఇవ్వండి."
        } else {
            "సరే మామ, మీ $workflowLabel సిద్ధంగా ఉంది. స్క్రీన్‌పై చదవండి లేదా షేర్ / CSV ఎక్స్‌పోర్ట్ చేయండి."
        }
        VoiceLanguage.ENGLISH -> if (needsApproval) {
            "Sare mama, your $workflowLabel draft is ready. Please review and approve on screen before sending or submitting."
        } else {
            "Sare mama, your $workflowLabel is ready on screen. You can share it as text or export CSV."
        }
    }

    fun buildApprovalPrompt(
        workflowLabel: String,
        language: VoiceLanguage
    ): String = when (language) {
        VoiceLanguage.TELUGU ->
            "అనుమతి అవసరం: ఈ $workflowLabel డ్రాఫ్ట్‌ను సమీక్షించండి. మీ స్పష్టమైన అనుమతి లేకుండా ఏ ఈమెయిల్ పంపను, ఫిర్యాదు సబ్మిట్ చేయను, ఫైల్ డిలీట్ చేయను లేదా పేమెంట్ చేయను."
        VoiceLanguage.ENGLISH ->
            "Approval Checkpoint: Review this $workflowLabel draft. I will NOT send emails, submit complaints, delete files, or make payments without your explicit approval."
    }

    /**
     * Wraps a generic multi-step goal with explicit 5-step instructions for AI providers.
     */
    fun buildGenericMultiStepPrompt(goal: String, language: VoiceLanguage): String {
        val langLabel = when (language) {
            VoiceLanguage.TELUGU -> "Telugu (with English legal/technical terms kept clear where helpful)"
            VoiceLanguage.ENGLISH -> "clear, professional English"
        }
        return """
            [AUTONOMOUS 5-STEP AGENT TASK]
            Language: $langLabel
            Follow this exact execution flow in your output:
            1. PLAN: Briefly list the step-by-step action plan.
            2. GATHER & OPEN: List any official .gov.in portals, apps, or evidence/inputs required.
            3. EXECUTE: Perform all safe drafting, sorting, timeline creation, or data structuring completely (copy-ready tables/CSV/drafts).
            4. APPROVAL CHECKPOINT: Clearly pause and ask explicit user approval before sending emails, submitting complaints, deleting files, or making payments.
            5. FINAL RESULT: Present the final structured, share/export-ready output.

            Default complainant/sender details (only when drafting official letters/complaints):
            - Name: ${WorkflowPromptTemplates.DEFAULT_SENDER_NAME}
            - Mobile: ${WorkflowPromptTemplates.DEFAULT_SENDER_MOBILE}

            User Goal:
            $goal
        """.trimIndent()
    }
}
