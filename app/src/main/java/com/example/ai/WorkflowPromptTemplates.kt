package com.example.ai

import android.net.Uri
import com.example.model.VoiceLanguage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Ready-to-use Telugu, Tanglish & English prompt builders and offline starter templates
 * for Hasini's legal, government, email, reporting, business, and personal-ledger workflows.
 *
 * Pre-fills default applicant/sender details on official letters and applications
 * while keeping explicit user confirmation mandatory before sending emails, deleting files,
 * or submitting forms/payments.
 */
object WorkflowPromptTemplates {
    const val DEFAULT_SENDER_NAME = "Upendra Sayaboyina (సాయబోయిన ఉపేంద్ర)"
    const val DEFAULT_SENDER_NAME_EN = "Upendra Sayaboyina"
    const val DEFAULT_SENDER_NAME_TE = "సాయబోయిన ఉపేంద్ర"
    const val DEFAULT_SENDER_MOBILE = "8096763405"

    enum class WorkflowKind(val label: String, val isStructured: Boolean = true) {
        CHAT_TIMELINE("Chat Chronological Timeline"),
        AUDIO_ANALYSIS("Audio Recording Analysis"),
        COMPLAINT_LETTER("Official Complaint Letter"),
        CYBERCRIME_COMPLAINT("Cybercrime Complaint (1930 / Portal)"),
        AGENT_BROKER_COMPLAINT("Agent / Broker / Middleman Complaint"),
        CONSUMER_COURT_DRAFT("Consumer Court Complaint Draft"),
        EVIDENCE_ANNEXURES_ORGANIZER("Evidence Organizer & Annexures Index"),
        EVIDENCE_PDF_REPORT("Evidence-Backed PDF Report Outline"),
        GMAIL_SEARCH("Gmail Search Query Builder", isStructured = false),
        GMAIL_READ_SUMMARIZE("Gmail Thread Summary"),
        GMAIL_URGENT_DETECT("Urgent Email Detection"),
        GMAIL_DRAFT_REPLY("Gmail Reply / Formal Email Draft"),
        GOVT_PORTALS_SEARCH("Official .gov.in / AP / TS Portal Lookup"),
        GOVT_SCHEMES("Government Schemes & Application Guide"),
        GOVT_COMPLAINT_GUIDE("Online Complaint Filing Guide"),
        RTI_APPLICATION("RTI Application (RTI Act, 2005)"),
        CONSUMER_COMPLAINT("Consumer Complaint"),
        BANKING_COMPLAINT("Banking / RBI Ombudsman Complaint"),
        OFFICER_LOOKUP("Department Officer Lookup"),
        BUSINESS_IDEAS("Business Ideas Research"),
        MARKET_RESEARCH("Market & Target Audience Research"),
        COMPETITOR_PRICE_COMPARE("Competitor & Product Price Comparison"),
        CUSTOMER_AD_COPY("Customer Ad & Promotional Copy"),
        BUSINESS_PLAN("Structured Business Plan"),
        BUSINESS_REPORT("Structured Business Report"),
        INCOME_EXPENSE_LEDGER("Daily Income & Expense CSV/Excel Ledger");

        val requiresFormalTone: Boolean
            get() = this in setOf(
                COMPLAINT_LETTER,
                CYBERCRIME_COMPLAINT,
                AGENT_BROKER_COMPLAINT,
                CONSUMER_COURT_DRAFT,
                EVIDENCE_ANNEXURES_ORGANIZER,
                EVIDENCE_PDF_REPORT,
                GMAIL_DRAFT_REPLY,
                RTI_APPLICATION,
                CONSUMER_COMPLAINT,
                BANKING_COMPLAINT,
                BUSINESS_PLAN,
                BUSINESS_REPORT
            )

        val requiresApprovalReminder: Boolean
            get() = this in setOf(
                GMAIL_DRAFT_REPLY,
                COMPLAINT_LETTER,
                CYBERCRIME_COMPLAINT,
                AGENT_BROKER_COMPLAINT,
                CONSUMER_COURT_DRAFT,
                RTI_APPLICATION,
                CONSUMER_COMPLAINT,
                BANKING_COMPLAINT,
                GOVT_COMPLAINT_GUIDE
            )

        val prefersCsvExport: Boolean
            get() = this == INCOME_EXPENSE_LEDGER ||
                this == CHAT_TIMELINE ||
                this == COMPETITOR_PRICE_COMPARE ||
                this == EVIDENCE_ANNEXURES_ORGANIZER
    }

    /**
     * Detects whether a spoken or typed Telugu, Tanglish, or English command requests
     * one of Hasini's structured workflows.
     */
    fun detectWorkflow(rawInput: String): WorkflowKind? {
        val text = rawInput.trim()
        if (text.length < 3) return null
        val lower = text.lowercase(Locale.ROOT)

        return when {
            // 1. Income & Expense CSV/Excel Ledger
            containsAny(
                lower,
                "income expense", "income and expense", "daily ledger", "excel table", "csv table",
                "aadayam kharchu", "aadayam karchu", "kharchula table", "roju karchulu", "net balance",
                "ఆదాయం ఖర్చు", "ఆదాయ ఖర్చుల", "రోజువారీ ఖర్చు", "ఎక్సెల్ టేబుల్", "సిఎస్‌వి", "లెడ్జర్"
            ) -> WorkflowKind.INCOME_EXPENSE_LEDGER

            // 2. Chat-based Chronological Timeline
            containsAny(
                lower,
                "chat timeline", "chronological timeline", "make timeline", "create timeline",
                "event timeline", "date wise timeline", "timeline table", "whatsapp timeline",
                "టైమ్‌లైన్", "టైమ్ లైన్", "క్రమంలో టైమ్", "తేదీల వారీగా", "చాట్ టైమ్"
            ) -> WorkflowKind.CHAT_TIMELINE

            // 3. Audio Recording Transcript / Description Analysis
            containsAny(
                lower,
                "audio analysis", "analyze audio", "recording analysis", "transcript analysis",
                "analyze transcript", "call recording analysis", "contradictions", "admissions",
                "ఆడియో విశ్లేషణ", "రికార్డింగ్ విశ్లేషణ", "ట్రాన్స్‌క్రిప్ట్", "ఆడియో అనాలిసిస్"
            ) -> WorkflowKind.AUDIO_ANALYSIS

            // 4. Evidence-Backed PDF Report Structure
            containsAny(
                lower,
                "pdf report", "evidence report", "report outline", "evidence pdf", "relief requested",
                "case report structure", "పిడిఎఫ్ రిపోర్ట్", "పి.డి.ఎఫ్ రిపోర్ట్", "సాక్ష్యాలతో రిపోర్ట్",
                "ఆధారాలతో రిపోర్ట్"
            ) -> WorkflowKind.EVIDENCE_PDF_REPORT

            // 4b. Cybercrime Complaint (National Cybercrime Portal / 1930)
            containsAny(
                lower,
                "cybercrime", "cyber crime", "cyber fraud", "online fraud", "upi fraud", "scam complaint",
                "1930 complaint", "1930 cyber", "సైబర్ క్రైమ్", "సైబర్ మోసం", "ఆన్‌లైన్ మోసం", "1930 ఫిర్యాదు",
                "cyber complaint", "utr fraud"
            ) -> WorkflowKind.CYBERCRIME_COMPLAINT

            // 4c. Complaint Against Agents / Brokers / Middlemen
            containsAny(
                lower,
                "agent complaint", "broker complaint", "middleman complaint", "against agent", "against broker",
                "commission dispute", "misrepresentation", "breach of promise", "agent chesadu", "broker mosam",
                "ఏజెంట్ ఫిర్యాదు", "బ్రోకర్ ఫిర్యాదు", "మధ్యవర్తి ఫిర్యాదు", "ఏజెంట్ మోసం", "బ్రోకర్ మోసం",
                "కమిషన్ వివాదం"
            ) -> WorkflowKind.AGENT_BROKER_COMPLAINT

            // 4d. Consumer Court Complaint Draft (District/State Commission)
            containsAny(
                lower,
                "consumer court", "consumer commission", "district commission", "state commission",
                "dcdrc", "scdrc", "redressal commission", "consumer court draft", "cause of action",
                "వినియోగదారుల కోర్టు", "కన్స్యూమర్ కోర్టు", "జిల్లా కమిషన్", "రాష్ట్ర కమిషన్"
            ) -> WorkflowKind.CONSUMER_COURT_DRAFT

            // 4e. Evidence Organization & Annexures Generator (Chat / Audio / PDF -> sorted by date + Annexure-A/B/C)
            containsAny(
                lower,
                "annexure", "annexures", "organize evidence", "evidence organize", "sort evidence",
                "evidence by date", "evidence index", "evidence cover", "evidence list", "chat audio pdf",
                "సాక్ష్యాలు అమర్చు", "సాక్ష్యాలను అమర్చు", "ఆధారాలు అమర్చు", "అనెక్స్చర్", "అనుబంధాలు",
                "అనుబంధాల జాబితా", "తేదీల వారీగా సాక్ష్యాలు"
            ) -> WorkflowKind.EVIDENCE_ANNEXURES_ORGANIZER

            // 5. RTI Application (RTI Act, 2005)
            containsAny(
                lower,
                "rti application", "rti letter", "draft rti", "write rti", "right to information",
                "rti act", "సమాచార హక్కు", "ఆర్టీఐ", "ఆర్.టి.ఐ", "rti rayi", "rti rayandi"
            ) -> WorkflowKind.RTI_APPLICATION

            // 6. Consumer Complaint (Helpline / General)
            containsAny(
                lower,
                "consumer complaint", "consumer forum", "e-daakhil", "edaakhil",
                "national consumer helpline", "వినియోగదారుల ఫిర్యాదు", "కన్స్యూమర్ కంప్లయింట్",
                "కన్స్యూమర్ ఫోరం"
            ) -> WorkflowKind.CONSUMER_COMPLAINT

            // 7. Banking Complaint / Ombudsman
            containsAny(
                lower,
                "banking complaint", "bank complaint", "rbi ombudsman", "ombudsman complaint",
                "unauthorized transaction", "bank fraud", "service deficiency", "bank letter",
                "బ్యాంక్ ఫిర్యాదు", "బ్యాంకింగ్ కంప్లయింట్", "ఆర్బీఐ ఫిర్యాదు", "బ్యాంకు ఫిర్యాదు",
                "బ్యాంకు మోసం"
            ) -> WorkflowKind.BANKING_COMPLAINT

            // 8. Official Complaint Letter (General, Police, Municipal, Telecom)
            containsAny(
                lower,
                "complaint letter", "police complaint", "municipal complaint", "telecom complaint",
                "draft complaint", "write complaint", "fir draft", "phiryadu", "firyadu",
                "ఫిర్యాదు లేఖ", "కంప్లయింట్ లెటర్", "పోలీస్ ఫిర్యాదు", "మునిసిపల్ ఫిర్యాదు",
                "టెలికాం ఫిర్యాదు", "ఫిర్యాదు రాయి", "ఫిర్యాదు రాయండి"
            ) -> WorkflowKind.COMPLAINT_LETTER

            // 9. Gmail / Email Tasks
            containsAny(
                lower,
                "urgent email", "important email", "priority email", "urgent mail", "important mail",
                "ముఖ్యమైన మెయిల్స్", "అర్జెంట్ మెయిల్", "అత్యవసర ఈమెయిల్"
            ) -> WorkflowKind.GMAIL_URGENT_DETECT

            containsAny(
                lower,
                "summarize email", "email thread", "read old email", "old emails", "mail summary",
                "మెయిల్ సారాంశం", "పాత మెయిల్స్", "ఈమెయిల్ చదువు", "మెయిల్ చదువు"
            ) -> WorkflowKind.GMAIL_READ_SUMMARIZE

            containsAny(
                lower,
                "draft email", "draft mail", "write email", "email reply", "reply email",
                "formal email", "complaint email", "attachment checklist", "మెయిల్ రాయి",
                "ఈమెయిల్ రాయి", "ఈమెయిల్ డ్రాఫ్ట్", "మెయిల్ రిప్లై"
            ) -> WorkflowKind.GMAIL_DRAFT_REPLY

            containsAny(
                lower,
                "gmail search", "search gmail", "search email", "find email", "has:attachment",
                "from:", "subject:", "gmail lo", "మెయిల్ వెతుకు", "జీమెయిల్‌లో వెతుకు", "జీమెయిల్ సెర్చ్"
            ) -> WorkflowKind.GMAIL_SEARCH

            // 10. Government & Legal Portals / Schemes / Officers / Guides
            containsAny(
                lower,
                "officer lookup", "department officer", "nodal officer", "grievance officer",
                "tahsildar", "collector office", "police station officer", "అధికారి వివరాలు",
                "నోడల్ ఆఫీసర్", "డిపార్ట్‌మెంట్ ఆఫీసర్", "ఆఫీసర్ నంబర్"
            ) -> WorkflowKind.OFFICER_LOOKUP

            containsAny(
                lower,
                "online complaint filing", "how to file complaint", "complaint portal", "cpgrams",
                "spandana", "pgrs", "prajavani", "ఆన్‌లైన్ ఫిర్యాదు ఎలా", "కంప్లయింట్ ఎలా చేయాలి",
                "స్పందన", "ప్రజావాణి"
            ) -> WorkflowKind.GOVT_COMPLAINT_GUIDE

            containsAny(
                lower,
                "government scheme", "govt scheme", "ap scheme", "telangana scheme", "eligibility",
                "prabhutva pathakalu", "pathakam", "పథకం", "పథకాలు", "ప్రభుత్వ పథకాలు", "అర్హత"
            ) -> WorkflowKind.GOVT_SCHEMES

            containsAny(
                lower,
                "gov.in", "government portal", "govt website", "official portal", "ap portal",
                "telangana portal", "mee seva", "meeseva", "ప్రభుత్వ వెబ్‌సైట్", "ప్రభుత్వ పోర్టల్",
                "మీసేవ", "అధికారిక వెబ్"
            ) -> WorkflowKind.GOVT_PORTALS_SEARCH

            // 11. Business & Market Workflows
            containsAny(
                lower,
                "business plan", "startup plan", "బిజినెస్ ప్లాన్", "వ్యాపార ప్రణాళిక"
            ) -> WorkflowKind.BUSINESS_PLAN

            containsAny(
                lower,
                "business report", "sales report", "monthly report", "బిజినెస్ రిపోర్ట్", "వ్యాపార నివేదిక"
            ) -> WorkflowKind.BUSINESS_REPORT

            containsAny(
                lower,
                "ad copy", "promotional copy", "customer ad", "marketing copy", "advertisement",
                "ప్రకటన", "యాడ్ కాపీ", "ప్రమోషన్ మెసేజ్", "కస్టమర్ యాడ్"
            ) -> WorkflowKind.CUSTOMER_AD_COPY

            containsAny(
                lower,
                "competitor price", "price comparison", "compare price", "compare prices",
                "amazon flipkart", "rate comparison", "ధర పోల్చు", "ధరల పోలిక", "రేటు పోల్చు"
            ) -> WorkflowKind.COMPETITOR_PRICE_COMPARE

            containsAny(
                lower,
                "market research", "target market", "target audience", "customer segment",
                "మార్కెట్ రీసెర్చ్", "టార్గెట్ మార్కెట్", "మార్కెట్ విశ్లేషణ"
            ) -> WorkflowKind.MARKET_RESEARCH

            containsAny(
                lower,
                "business idea", "business ideas", "startup idea", "vyaparam idea",
                "బిజినెస్ ఐడియా", "బిజినెస్ ఐడియాలు", "వ్యాపార ఐడియా"
            ) -> WorkflowKind.BUSINESS_IDEAS

            else -> null
        }
    }

    /**
     * Builds a comprehensive, copy-ready system+user prompt for the selected workflow.
     */
    fun buildWorkflowPrompt(
        kind: WorkflowKind,
        userInput: String,
        language: VoiceLanguage
    ): String {
        val today = SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Date())
        val langLabel = when (language) {
            VoiceLanguage.TELUGU -> "Telugu (తెలుగు) with English legal/technical terms kept clear where helpful"
            VoiceLanguage.ENGLISH -> "clear, professional English"
        }
        val toneLine = if (kind.requiresFormalTone) {
            "Use a respectful, formal, legally accurate tone. Output COMPLETE, copy-ready structured text."
        } else {
            "Keep a helpful, practical tone (friendly 'Sare mama' feel in Telugu intro if brief) followed by COMPLETE, structured, copy-ready output."
        }
        val approvalLine = if (kind.requiresApprovalReminder) {
            "\nCRITICAL: End with a short line asking explicit user confirmation before sending any email, deleting files, submitting forms, or making payments."
        } else {
            ""
        }

        val spec = when (kind) {
            WorkflowKind.CHAT_TIMELINE -> """
                Create a Chat-based Chronological Timeline using a clean table format:
                | Date | Event | Details | Source/Evidence |
                Preserve exact dates/times, quote key statements faithfully, flag missing dates as [Date Needed], and end with a CSV-exportable summary block.
            """.trimIndent()

            WorkflowKind.AUDIO_ANALYSIS -> """
                Analyze the audio recording transcript or description under these exact headings:
                1. Key Facts
                2. Dates & Timeline Mentions
                3. Admissions / Commitments
                4. Contradictions / Inconsistencies
                5. Action Items & Next Steps
                Note clearly where original audio verification is recommended.
            """.trimIndent()

            WorkflowKind.COMPLAINT_LETTER -> """
                Draft a complete, ready-to-submit Official Complaint Letter (General / Police / Municipal / Telecom as requested).
                Pre-fill applicant/sender details:
                - Name: $DEFAULT_SENDER_NAME
                - Mobile: $DEFAULT_SENDER_MOBILE
                - Date: $today
                - Address: [Applicant Address]
                Include: To, Subject, Reference, Facts in chronological numbered points, Requested Action/Relief, Attachments/Annexures Checklist, and Signature Block.
            """.trimIndent()

            WorkflowKind.CYBERCRIME_COMPLAINT -> """
                Draft a complete, formal **Cybercrime Complaint** structured for the **National Cybercrime Reporting Portal (https://cybercrime.gov.in) & Helpline 1930**:
                - Complainant: $DEFAULT_SENDER_NAME | Mobile: $DEFAULT_SENDER_MOBILE | Date: $today | Address: [Complainant Address]
                - Incident Category & Date/Time of Incident: [UPI/Online/Phishing/Investment/Other Fraud]
                - Fraud Amount (INR): [Amount]
                - Transaction IDs / UTR Numbers / Bank & Payment App Details: [List each Txn ID, UTR, Date, Time, Amount]
                - Suspect Details: [Phone Number(s), UPI ID(s), Bank Account/IFSC, Website/App Link, Social Handle]
                - Chronological Incident Summary (numbered points)
                - Evidence Summary & Annexures (Annexure-A: Bank/UPI Statement, Annexure-B: Screenshots/Chats, Annexure-C: Audio/Call Logs)
                - Action Requested: Immediate Lien/Account Freeze, Refund Recovery, FIR / Investigation under IT Act & BNS
                - Declaration & Signature Block
            """.trimIndent()

            WorkflowKind.AGENT_BROKER_COMPLAINT -> """
                Draft a formal **Complaint Against Agent / Broker / Middleman** ready for Police / Consumer Authority / Regulatory body / Legal Notice:
                - Complainant: $DEFAULT_SENDER_NAME | Mobile: $DEFAULT_SENDER_MOBILE | Date: $today | Address: [Complainant Address]
                - Opposite Party (Agent / Broker / Middleman Details): [Full Name, Agency/Firm Name, Phone, Address, License/RERA/ID if any]
                - Core Grievance Categories (address all relevant):
                  1. Misrepresentation / False Promises made
                  2. Commission / Fee / Advance Money Dispute (with exact INR & payment proofs)
                  3. Breach of Promise / Non-Performance of Agreed Terms
                - Chronological Sequence of Events & Communications
                - Evidence & Annexures Index (Annexure-A, Annexure-B, Annexure-C...)
                - Specific Relief Requested: Full Refund of [Amount] + Interest/Damages + Disciplinary/Legal Action within 15 days
                - Signature Block & Verification Note
            """.trimIndent()

            WorkflowKind.CONSUMER_COURT_DRAFT -> """
                Draft a complete **Consumer Court Complaint** in official **District / State Consumer Disputes Redressal Commission (Consumer Protection Act, 2019 / e-Daakhil)** format:
                1. Cause Title: `BEFORE THE HON'BLE [DISTRICT / STATE] CONSUMER DISPUTES REDRESSAL COMMISSION AT [CITY]`
                2. Complainant Details: $DEFAULT_SENDER_NAME | Mobile: $DEFAULT_SENDER_MOBILE | Address: [Complainant Address]
                3. Opposite Party(ies) Details: [Company / Seller / Service Provider Name, Registered Address, Email/Phone]
                4. Pecuniary & Territorial Jurisdiction
                5. Facts of the Case (chronological numbered paragraphs with dates, invoice/order/UTR numbers, amounts)
                6. Deficiency in Service / Unfair Trade Practice
                7. Cause of Action (when and where it first arose and continues)
                8. Limitation (confirm within the 2-year statutory limitation period under Section 69, Consumer Protection Act, 2019)
                9. Relief & Compensation Claimed (Refund INR + Interest + Mental Agony/Harassment Compensation + Litigation Costs)
                10. List of Annexures (Annexure-A, Annexure-B, Annexure-C...)
                11. Verification Block (`Verified at [City] on $today by $DEFAULT_SENDER_NAME`)
            """.trimIndent()

            WorkflowKind.EVIDENCE_ANNEXURES_ORGANIZER -> {
                val sortedPreview = extractAndSortEvidenceEntries(userInput)
                """
                    Organize all provided evidence (Chat logs, Audio transcripts/descriptions, PDF text/documents, Receipts) into a **court- and complaint-ready Evidence Package**:
                    1. Sorted Evidence Table (strictly sorted chronologically by date):
                       | Date | Type [Chat/Audio/PDF/Receipt] | Key Fact | Source |
                    2. Complete Chronological Event Timeline (numbered by date/time, flagging missing dates as [Date Needed])
                    3. Numbered Annexures Index & Ready-to-Print Cover Labels:
                       - **Annexure-A**: [Title, Date, Type, Key Fact, Verification Status]
                       - **Annexure-B**: ...
                       - **Annexure-C**: ...
                    4. Contradictions / Missing Documents Checklist
                    5. CSV-exportable summary block (`Date,Type,Key Fact,Source,Annexure`).
                    Deterministic pre-sort detected from input:
                    $sortedPreview
                """.trimIndent()
            }

            WorkflowKind.EVIDENCE_PDF_REPORT -> """
                Structure a complete Evidence-Backed PDF Report Outline with these exact sections:
                1. Title Page (Title, Prepared By: $DEFAULT_SENDER_NAME, Mobile: $DEFAULT_SENDER_MOBILE, Date: $today)
                2. Executive Summary
                3. Chronological Timeline Table (Date | Event | Details | Source/Evidence)
                4. Evidence Index / List (Exhibit ID | Description | File/Format | Verification Status)
                5. Relief Requested & Legal/Administrative Next Steps
            """.trimIndent()

            WorkflowKind.GMAIL_SEARCH -> """
                Build exact Gmail search operator queries using `from:`, `subject:`, `has:attachment`, `after:`, `before:`, and keyword combinations.
                Also give a brief tip on what to check in the results. Suggested query: `${buildGmailSearchQuery(userInput)}`.
            """.trimIndent()

            WorkflowKind.GMAIL_READ_SUMMARIZE -> """
                Summarize the email thread clearly with:
                - Thread Subject & Participants
                - Chronological Key Points
                - Decisions / Deadlines / Pending Replies
                - Referenced Attachments
            """.trimIndent()

            WorkflowKind.GMAIL_URGENT_DETECT -> """
                Identify urgent/important emails and categorize them as:
                - CRITICAL (Action Today / Deadlines / Legal / Banking / Government)
                - HIGH (Pending Replies / Important Contacts)
                - NORMAL (FYI / Newsletters)
                Include reason for urgency and recommended next action.
            """.trimIndent()

            WorkflowKind.GMAIL_DRAFT_REPLY -> """
                Draft a complete, copy-ready Gmail reply or formal complaint email with:
                - To / Cc placeholders
                - Clear Subject line
                - Professional Salutation & Structured Body
                - Signature: $DEFAULT_SENDER_NAME | Mobile: $DEFAULT_SENDER_MOBILE
                - Attachment Checklist
                Remind the user to review and explicitly approve before sending.
            """.trimIndent()

            WorkflowKind.GOVT_PORTALS_SEARCH -> """
                List verified official `.gov.in` / Andhra Pradesh / Telangana government portals relevant to the query.
                Provide portal name, official URL (only verified `.gov.in` / state domains), purpose, and documents typically required.
            """.trimIndent()

            WorkflowKind.GOVT_SCHEMES -> """
                Explain relevant AP / Telangana / Central Government schemes with:
                1. Scheme Name & Official Portal
                2. Benefits
                3. Eligibility Criteria
                4. Required Documents
                5. Step-by-Step Application Procedure
            """.trimIndent()

            WorkflowKind.GOVT_COMPLAINT_GUIDE -> """
                Provide a clear step-by-step online complaint filing guide covering:
                - Official portal (.gov.in / CPGRAMS / AP PGRS / TS Prajavani as applicable)
                - Required documents & evidence formats
                - Exact submission steps
                - Tracking grievance number & escalation path
            """.trimIndent()

            WorkflowKind.RTI_APPLICATION -> """
                Draft a formal RTI Application under the **Right to Information Act, 2005** (Section 6(1)):
                - To: The Public Information Officer (PIO), [Department & Address]
                - Applicant Name: $DEFAULT_SENDER_NAME
                - Mobile: $DEFAULT_SENDER_MOBILE
                - Address: [Applicant Address]
                - Date: $today
                - Subject: Application seeking information under Section 6(1) of the RTI Act, 2005
                - Numbered specific information requests
                - Fee payment placeholder (Rs. 10 IPO / Court Fee Stamp / Online)
                - 30-day statutory reply period note & Signature Block
            """.trimIndent()

            WorkflowKind.CONSUMER_COMPLAINT -> """
                Draft a formal Consumer Complaint (National Consumer Helpline / e-Daakhil / District Consumer Commission):
                - Complainant: $DEFAULT_SENDER_NAME, Mobile: $DEFAULT_SENDER_MOBILE, Date: $today
                - Opposite Party (Company/Seller) placeholder
                - Transaction / Invoice / Order details placeholders
                - Statement of Facts (numbered)
                - Deficiency in Service / Unfair Trade Practice
                - Relief / Compensation / Refund Requested
                - Evidence & Attachment Checklist
            """.trimIndent()

            WorkflowKind.BANKING_COMPLAINT -> """
                Draft a formal **Banking Complaint Letter** covering Branch Manager, Principal Nodal Officer, AND **RBI Integrated Ombudsman (`https://cms.rbi.org.in`)** escalation format:
                - Account Holder / Complainant: $DEFAULT_SENDER_NAME, Mobile: $DEFAULT_SENDER_MOBILE, Date: $today, Address: [Address]
                - Bank Name / Branch / Account No. / Card Last 4 / IFSC placeholders
                - Grievance Category: [Unauthorized Transaction / Online Fraud / Service Deficiency / Failed Reversal / Wrong Charges]
                - Transaction ID / UTR / Date / Time / Disputed Amount (INR) placeholders
                - Chronological Statement of Facts (numbered points, noting date of first report to bank)
                - Specific Resolution & Timeline Requested (referencing RBI Customer Protection / Zero-Liability guidelines where applicable)
                - Ombudsman Escalation Note (if unresolved within 30 days or rejected)
                - Supporting Documents & Annexures Checklist (Annexure-A: Bank Statement, Annexure-B: Complaint Copy/Ack, Annexure-C: SMS/Email Alerts)
                - Signature Block
            """.trimIndent()

            WorkflowKind.OFFICER_LOOKUP -> """
                Use live search to find relevant official government department officers, Public Information Officers (PIOs), Nodal Officers, or grievance redressal contacts (designation, office, official `.gov.in` directory URL, helpline/email if publicly listed). Never invent phone numbers or emails.
            """.trimIndent()

            WorkflowKind.BUSINESS_IDEAS -> """
                Provide practical, realistic business ideas tailored to India / AP / Telangana with:
                - Idea & Target Customer
                - Approximate Starting Investment (INR)
                - Revenue Model
                - Key First Steps & Risks
            """.trimIndent()

            WorkflowKind.MARKET_RESEARCH -> """
                Deliver structured Market & Target Market Research covering:
                1. Market Demand & Trends
                2. Target Customer Segments (Demographics, Needs, Location)
                3. Pricing Bands & Margin Expectations
                4. Acquisition Channels (Offline, WhatsApp, Social, Marketplaces)
                5. Key Risks & Differentiators
            """.trimIndent()

            WorkflowKind.COMPETITOR_PRICE_COMPARE -> """
                Compare product/competitor pricing in a clean table:
                | Product / Competitor | Platform (Amazon / Flipkart / Local) | Price (INR) | Key Features / Pros | Cons |
                Also include a brief recommendation and Amazon/Flipkart search note.
            """.trimIndent()

            WorkflowKind.CUSTOMER_AD_COPY -> """
                Create copy-ready promotional copy in 3 formats:
                1. Short WhatsApp / Status Message
                2. Social Media / Instagram / Facebook Caption (with CTA & hashtags)
                3. Punchy Poster / Flyer Headline + Offer Bullet Points
            """.trimIndent()

            WorkflowKind.BUSINESS_PLAN -> """
                Draft a complete, structured Business Plan:
                1. Executive Summary
                2. Products / Services & Value Proposition
                3. Target Market & Competitors
                4. Operations & Staffing
                5. Marketing & Sales Strategy
                6. Startup Budget & Financial Projections (INR)
                7. 90-Day Launch Checklist
            """.trimIndent()

            WorkflowKind.BUSINESS_REPORT -> """
                Produce a structured Business Report:
                1. Report Title & Date ($today)
                2. Executive Summary
                3. Key Metrics & Highlights Table
                4. Challenges & Observations
                5. Recommendations & Action Plan
            """.trimIndent()

            WorkflowKind.INCOME_EXPENSE_LEDGER -> """
                Generate a clean, Excel/CSV-ready Daily Income & Expense Ledger table using these exact columns:
                Date,Description,Category,Income,Expense,Total,Net Balance
                Provide the CSV block inside plain lines (no extra chatter inside the CSV rows) starting with the header row, using real numbers from the user's message (or clearly marked sample rows if none were provided), and compute accurate Total Income, Total Expense, and Net Balance.
            """.trimIndent()
        }

        return """
            [WORKFLOW: ${kind.label}]
            Language: $langLabel
            $toneLine
            $spec$approvalLine

            User Request:
            $userInput
        """.trimIndent()
    }

    /**
     * Generates a smart Gmail search query (`from:` / `subject:` / `has:attachment`).
     */
    fun buildGmailSearchQuery(rawInput: String): String {
        val text = rawInput.trim()
        val lower = text.lowercase(Locale.ROOT)
        val parts = mutableListOf<String>()

        Regex("\\bfrom\\s+([a-zA-Z0-9._@-]+)", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.getOrNull(1)?.let { sender ->
                parts.add("from:$sender")
            }
        Regex("\\bsubject\\s+([^,;]+)", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.getOrNull(1)?.trim()?.take(40)?.let { subj ->
                parts.add("subject:($subj)")
            }
        if (lower.contains("attachment") || lower.contains("pdf") || lower.contains("receipt") ||
            lower.contains("invoice") || lower.contains("bill") || lower.contains("అటాచ్మెంట్")
        ) {
            parts.add("has:attachment")
        }
        if (lower.contains("unread") || lower.contains("చదవని")) {
            parts.add("is:unread")
        }

        if (parts.isEmpty()) {
            val cleaned = text
                .replace(Regex("\\b(?:gmail|email|mail|search|find|open|lo|show|me|read|వెతుకు|చూపించు|తెరువు|జీమెయిల్|మెయిల్)\\b", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.isNotBlank()) parts.add(cleaned)
        }
        return parts.joinToString(" ").ifBlank { "in:inbox" }
    }

    /**
     * Builds Amazon India and Flipkart search URLs for instant online price comparison.
     */
    fun buildPriceComparisonUrls(productQuery: String): Pair<String, String> {
        val clean = productQuery.trim().ifBlank { "best seller" }
        val encoded = Uri.encode(clean)
        return Pair(
            "https://www.amazon.in/s?k=$encoded",
            "https://www.flipkart.com/search?q=$encoded"
        )
    }

    /**
     * Offline copy-ready starter template used when no AI API key is configured
     * or when the user is temporarily offline.
     */
    fun buildQuickTemplate(
        kind: WorkflowKind,
        topic: String,
        language: VoiceLanguage
    ): String {
        val today = SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Date())
        val cleanTopic = topic.trim().ifBlank { kind.label }
        return when (kind) {
            WorkflowKind.INCOME_EXPENSE_LEDGER -> """
                Date,Description,Category,Income,Expense,Total,Net Balance
                $today,Opening Entry,General,0,0,0,0
                $today,$cleanTopic,Misc,0,0,0,0
            """.trimIndent()

            WorkflowKind.CHAT_TIMELINE -> """
                | Date | Event | Details | Source/Evidence |
                |---|---|---|---|
                | $today | [Event] | $cleanTopic | [Chat/Screenshot] |
            """.trimIndent()

            WorkflowKind.AUDIO_ANALYSIS -> """
                Audio Analysis — $cleanTopic ($today)
                1. Key Facts:
                   - [Add key verified points]
                2. Dates Mentioned:
                   - [Add dates/times]
                3. Admissions / Commitments:
                   - [Quote exact admissions]
                4. Contradictions:
                   - [Note inconsistencies]
                5. Action Items:
                   - [Next steps]
            """.trimIndent()

            WorkflowKind.EVIDENCE_PDF_REPORT -> """
                Title: Evidence-Backed Report — $cleanTopic
                Prepared By: $DEFAULT_SENDER_NAME | Mobile: $DEFAULT_SENDER_MOBILE
                Date: $today

                1. Executive Summary
                2. Chronological Timeline Table (Date | Event | Details | Source/Evidence)
                3. Evidence List (Exhibit ID | Description | File)
                4. Relief Requested
            """.trimIndent()

            WorkflowKind.RTI_APPLICATION -> """
                To:
                The Public Information Officer (PIO),
                [Department Name & Office Address]

                From:
                $DEFAULT_SENDER_NAME
                Mobile: $DEFAULT_SENDER_MOBILE
                Address: [Your Address]
                Date: $today

                Subject: Application seeking information under Section 6(1) of the RTI Act, 2005 — $cleanTopic

                Respected Sir/Madam,
                Please provide the following certified information within 30 days under the RTI Act, 2005:
                1. [Specific record / order / status details]
                2. [Action taken report with dates]

                Fee Details: Rs. 10 (IPO / Court Fee Stamp / Online Reference: [Ref No.])

                Yours faithfully,
                $DEFAULT_SENDER_NAME
                Mobile: $DEFAULT_SENDER_MOBILE

                (Review details and confirm before submitting.)
            """.trimIndent()

            WorkflowKind.CYBERCRIME_COMPLAINT -> """
                === CYBERCRIME COMPLAINT (1930 / cybercrime.gov.in) ===
                Complainant: $DEFAULT_SENDER_NAME
                Mobile: $DEFAULT_SENDER_MOBILE
                Date: $today
                Address: [Your Address]

                1. Incident Details:
                   - Date & Time: [DD-MM-YYYY, HH:MM]
                   - Fraud Category: [UPI / Online / Phishing / Investment / Other]
                   - Fraud Amount (INR): [Amount]
                2. Transaction IDs / UTR Numbers:
                   - [UTR / Txn ID | Date | Amount | Bank/App]
                3. Suspect Details:
                   - Suspect Phone(s): [Number]
                   - Suspect UPI ID / Account / IFSC: [Details]
                   - Suspicious Link / App / Social ID: [Details]
                4. Incident Description:
                   $cleanTopic
                5. Evidence Summary & Annexures:
                   - Annexure-A: Bank/UPI Transaction Statement
                   - Annexure-B: Chat / SMS / Payment Screenshots
                   - Annexure-C: Audio / Call Logs
                6. Relief Requested:
                   Immediate account freeze/lien via 1930/NCRP, recovery of defrauded amount, and necessary legal action.

                Signature: $DEFAULT_SENDER_NAME | Mobile: $DEFAULT_SENDER_MOBILE
                (Approval Checkpoint: Review all details and explicitly confirm before submitting on https://cybercrime.gov.in.)
            """.trimIndent()

            WorkflowKind.AGENT_BROKER_COMPLAINT -> """
                === COMPLAINT AGAINST AGENT / BROKER / MIDDLEMAN ===
                To: [Police Station / Consumer Authority / Regulatory Office]
                From: $DEFAULT_SENDER_NAME | Mobile: $DEFAULT_SENDER_MOBILE | Date: $today
                Address: [Your Address]

                Opposite Party (Agent / Broker / Middleman):
                - Name & Firm: [Name / Agency]
                - Phone / Address / ID: [Details]

                Subject: Formal Complaint for Misrepresentation, Breach of Promise & Refund — $cleanTopic

                1. Transaction & Commission/Advance Details: [INR Amount, Date, Receipt/UTR]
                2. Misrepresentation & Breach of Promise: [Exact false assurances vs actual outcome]
                3. Chronological Facts: [Dated sequence of events]
                4. Annexures: Annexure-A (Payment Proof), Annexure-B (Chat/Call Transcript), Annexure-C (Agreement/Brochure)
                5. Relief Requested: Full refund within 15 days + appropriate legal/disciplinary action.

                Yours faithfully,
                $DEFAULT_SENDER_NAME | Mobile: $DEFAULT_SENDER_MOBILE
                (Approval Checkpoint: Review and explicitly confirm before sending or submitting.)
            """.trimIndent()

            WorkflowKind.CONSUMER_COURT_DRAFT -> """
                BEFORE THE HON'BLE [DISTRICT / STATE] CONSUMER DISPUTES REDRESSAL COMMISSION AT [CITY]

                Complainant: $DEFAULT_SENDER_NAME
                Mobile: $DEFAULT_SENDER_MOBILE
                Address: [Complainant Address]
                vs.
                Opposite Party: [Company / Seller / Service Provider Name & Address]

                Subject: Consumer Complaint under Section 35 of the Consumer Protection Act, 2019 — $cleanTopic

                1. Facts of the Case: [Chronological numbered paragraphs with Order/Invoice/UTR & Dates]
                2. Deficiency in Service / Unfair Trade Practice: [State exact failure]
                3. Cause of Action: [First arose on DD-MM-YYYY at City and continues]
                4. Limitation: Filed within 2 years statutory limitation period under Section 69.
                5. Relief / Compensation Claimed:
                   - Refund: INR [Amount]
                   - Interest & Mental Agony Compensation: INR [Amount]
                   - Litigation Costs: INR [Amount]
                6. List of Annexures:
                   - Annexure-A: Invoice / Payment Proof
                   - Annexure-B: Chats / Emails / Legal Notice
                   - Annexure-C: Audio / PDF Supporting Records

                VERIFICATION:
                I, $DEFAULT_SENDER_NAME, hereby verify that the contents above are true and correct to the best of my knowledge.
                Verified at [City] on $today.

                Complainant Signature: $DEFAULT_SENDER_NAME | Mobile: $DEFAULT_SENDER_MOBILE
                (Approval Checkpoint: Review carefully and confirm explicitly before filing on https://edaakhil.nic.in.)
            """.trimIndent()

            WorkflowKind.EVIDENCE_ANNEXURES_ORGANIZER -> {
                val sorted = extractAndSortEvidenceEntries(topic)
                """
                    === EVIDENCE ORGANIZATION & ANNEXURES INDEX ===
                    Prepared For: $DEFAULT_SENDER_NAME | Mobile: $DEFAULT_SENDER_MOBILE | Date: $today

                    $sorted

                    (Ready to share as text or export to CSV for Excel.)
                """.trimIndent()
            }

            WorkflowKind.COMPLAINT_LETTER,
            WorkflowKind.CONSUMER_COMPLAINT,
            WorkflowKind.BANKING_COMPLAINT -> """
                To:
                [Concerned Officer / Branch Manager / Principal Nodal Officer / RBI Integrated Ombudsman]

                From:
                $DEFAULT_SENDER_NAME
                Mobile: $DEFAULT_SENDER_MOBILE
                Address: [Your Address]
                Date: $today

                Subject: Formal ${kind.label} — $cleanTopic

                Respected Sir/Madam,
                I wish to bring the following grievance to your kind attention:
                1. Facts: [Describe incident with exact dates, account/order/UTR/txn ID, amount]
                2. Supporting Evidence & Annexures: Annexure-A (Statement/Receipt), Annexure-B (Screenshots/Chat), Annexure-C (Prior Complaint/Audio)
                3. Relief Requested: [Refund / Reversal / Resolution / Action within specified days]
                4. Escalation Note (Banking): If unresolved within 30 days, this may be escalated to the RBI Integrated Ombudsman (https://cms.rbi.org.in).

                Yours sincerely,
                $DEFAULT_SENDER_NAME
                Mobile: $DEFAULT_SENDER_MOBILE

                (Approval Checkpoint: Review and confirm explicitly before sending or submitting.)
            """.trimIndent()

            WorkflowKind.GMAIL_SEARCH -> {
                val q = buildGmailSearchQuery(cleanTopic)
                if (language == VoiceLanguage.TELUGU) {
                    "జీమెయిల్ సెర్చ్ క్వెరీ: $q\n(దీనిని Gmail సెర్చ్ బార్‌లో పేస్ట్ చేయండి.)"
                } else {
                    "Gmail Search Query: $q\n(Paste directly into Gmail search bar.)"
                }
            }

            WorkflowKind.GMAIL_DRAFT_REPLY -> """
                To: [Recipient Email]
                Subject: $cleanTopic

                Respected Sir/Madam,

                [Write message details here]

                Attachment Checklist:
                - [Supporting PDF / Screenshot / Receipt]

                Regards,
                $DEFAULT_SENDER_NAME
                Mobile: $DEFAULT_SENDER_MOBILE

                (Please confirm explicitly before sending this email.)
            """.trimIndent()

            else -> """
                ${kind.label} — $cleanTopic ($today)
                Prepared for: $DEFAULT_SENDER_NAME | Mobile: $DEFAULT_SENDER_MOBILE

                Add your AI API key in Settings (Gemini / Groq / OpenRouter / Cloudflare / Mistral) for live web research and full auto-drafting.
            """.trimIndent()
        }
    }

    /**
     * Deterministically extracts dated lines from Chat logs, Audio transcripts/notes, PDF text,
     * and Receipts, sorts them chronologically, and generates a numbered Annexures Index
     * (`Annexure-A`, `Annexure-B`, `Annexure-C`...). Works 100% offline.
     */
    fun extractAndSortEvidenceEntries(rawInput: String): String {
        val dateRegex = Regex("""\b(\d{4}-\d{2}-\d{2}|\d{1,2}[/\-]\d{1,2}[/\-]\d{2,4})\b""")
        val lines = rawInput.lines()
            .map { it.trim() }
            .filter { it.length >= 6 }

        data class EvidenceRow(val sortKey: String, val displayDate: String, val type: String, val fact: String)

        val rows = lines.mapNotNull { line ->
            val match = dateRegex.find(line)
            val displayDate = match?.value ?: "[Date Needed]"
            val lower = line.lowercase(Locale.ROOT)
            val type = when {
                lower.contains("audio") || lower.contains("recording") || lower.contains("call") || lower.contains("ఆడియో") -> "Audio"
                lower.contains("pdf") || lower.contains("document") || lower.contains("notice") || lower.contains("పిడిఎఫ్") -> "PDF"
                lower.contains("receipt") || lower.contains("invoice") || lower.contains("utr") || lower.contains("upi") || lower.contains("payment") || lower.contains("రసీదు") -> "Receipt"
                lower.contains("chat") || lower.contains("whatsapp") || lower.contains("sms") || lower.contains("message") || lower.contains("చాట్") -> "Chat"
                else -> "Note"
            }
            if (match == null && lines.size == 1) {
                EvidenceRow("9999-99-99", "[Date Needed]", type, line.take(180))
            } else {
                EvidenceRow(normalizeDateSortKey(displayDate), displayDate, type, line.take(180))
            }
        }.sortedBy { it.sortKey }

        if (rows.isEmpty()) {
            val today = SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Date())
            return """
                | Date | Type | Key Fact | Source |
                |---|---|---|---|
                | $today | Chat | [Paste WhatsApp/SMS chat line] | Chat Screenshot |
                | $today | Audio | [Paste audio transcript key admission] | Call Recording |
                | $today | PDF | [Paste invoice/notice summary] | PDF Document |

                === ANNEXURES INDEX ===
                - Annexure-A: Chat Screenshot / Transcript ($today)
                - Annexure-B: Audio Recording Transcript ($today)
                - Annexure-C: Supporting PDF / Receipt ($today)
            """.trimIndent()
        }

        val tableLines = buildString {
            appendLine("| Date | Type | Key Fact | Source |")
            appendLine("|---|---|---|---|")
            rows.forEach { row ->
                val cleanFact = row.fact.replace("|", "/")
                appendLine("| ${row.displayDate} | ${row.type} | $cleanFact | ${row.type} Log |")
            }
            appendLine()
            appendLine("=== ANNEXURES INDEX & COVER LABELS ===")
            rows.forEachIndexed { idx, row ->
                val label = annexureLabel(idx)
                appendLine("- **$label** (${row.displayDate} · ${row.type}): ${row.fact.take(120)}")
            }
        }
        return tableLines.trim()
    }

    private fun annexureLabel(index: Int): String {
        val letter = ('A' + (index % 26))
        val suffix = if (index >= 26) "-${(index / 26) + 1}" else ""
        return "Annexure-$letter$suffix"
    }

    private fun normalizeDateSortKey(dateStr: String): String {
        if (dateStr.startsWith("[")) return "9999-99-99"
        val iso = Regex("""^(\d{4})-(\d{2})-(\d{2})$""").matchEntire(dateStr)
        if (iso != null) return dateStr
        val dmy = Regex("""^(\d{1,2})[/\-](\d{1,2})[/\-](\d{2,4})$""").matchEntire(dateStr)
        if (dmy != null) {
            val d = dmy.groupValues[1].padStart(2, '0')
            val m = dmy.groupValues[2].padStart(2, '0')
            val yRaw = dmy.groupValues[3]
            val y = if (yRaw.length == 2) "20$yRaw" else yRaw
            return "$y-$m-$d"
        }
        return "9999-99-99"
    }

    private fun containsAny(text: String, vararg cues: String): Boolean =
        cues.any { text.contains(it) }
}
