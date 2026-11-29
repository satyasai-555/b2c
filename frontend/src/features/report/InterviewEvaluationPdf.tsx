import { Document, Page, Text, View, StyleSheet, pdf } from "@react-pdf/renderer";
import { directPdfIssue, pdfSections, type ReportModel } from "./interviewReportModel";
const styles = StyleSheet.create({
    page: { paddingTop: 54, paddingBottom: 50, paddingHorizontal: 40, fontFamily: "Helvetica", fontSize: 10, color: "#1e1b55", lineHeight: 1.45 },
    header: { position: "absolute", top: 23, left: 40, right: 40, fontSize: 12, color: "#534db6", fontFamily: "Helvetica-Bold", borderBottomWidth: 1, borderBottomColor: "#d9ddff", paddingBottom: 5 },
    footer: { position: "absolute", bottom: 22, left: 40, right: 40, fontSize: 8, color: "#495c84", textAlign: "center" },
    title: { fontSize: 23, fontFamily: "Helvetica-Bold", marginBottom: 8 },
    context: { color: "#495c84", marginBottom: 10 },
    section: { fontSize: 14, color: "#534db6", fontFamily: "Helvetica-Bold", marginTop: 12, marginBottom: 6 },
    label: { fontFamily: "Helvetica-Bold", marginTop: 5, marginBottom: 2 },
    body: { marginBottom: 6 }
});
const printable = (s: string) => s.replace(/\r\n?/g, "\n").replace(/\t/g, "    ");
function InterviewEvaluationPdf({ model }: { model: ReportModel }) {
    return <Document title="WelHire Interview Feedback & Scorecard" author="WelHire">
        <Page size="A4" style={styles.page} wrap>
            <Text fixed style={styles.header}>WelHire | Private practice assessment</Text>
            <Text style={styles.title}>{model.title}</Text><Text style={styles.context}>{printable(model.context)}</Text>
            {pdfSections(model).map((section, i) => <View key={i}>
                <Text style={styles.section} minPresenceAhead={35}>{printable(section.title)}</Text>
                {section.lines.map((line, j) => <View key={j}>
                    <Text style={styles.label} minPresenceAhead={16}>{printable(line.label)}</Text>
                    <Text style={styles.body} orphans={2} widows={2}>{printable(line.text)}</Text>
                </View>)}
            </View>)}
            <Text fixed style={styles.footer} render={({pageNumber, totalPages}) => `WelHire | Private practice assessment | Page ${pageNumber} / ${totalPages}`} />
        </Page>
    </Document>;
}
export async function createEvaluationPdf(model: ReportModel): Promise<Blob> {
    const issue = directPdfIssue(model);
    if (issue) throw new Error(issue);
    return pdf(<InterviewEvaluationPdf model={model} />).toBlob();
}
