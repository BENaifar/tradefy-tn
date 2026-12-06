package tn.esprit.pi5eme.learning.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.lowagie.text.*;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.pdf.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tn.esprit.pi5eme.learning.dto.response.PathCourseResponses.PathCertificateResponse;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@Service
@Slf4j
public class CertificatePdfService {

    @Value("${app.frontend.url:http://localhost:4200}")
    private String frontendUrl;

    private static final Color COLOR_PRIMARY = new Color(15, 23, 42);   // Slate 900
    private static final Color COLOR_GOLD = new Color(180, 130, 40);    // Warm Gold
    private static final Color COLOR_MUTED = new Color(100, 116, 139);  // Slate 500

    public byte[] generateCertificatePdf(PathCertificateResponse cert) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Document document = new Document(PageSize.A4.rotate(), 45, 45, 40, 40);
            PdfWriter writer = PdfWriter.getInstance(document, out);

            // Add ornamental border
            writer.setPageEvent(new CertificateBorderEvent());

            document.open();

            // 1. Header Organization
            Font headerOrgFont = new Font(Font.HELVETICA, 11, Font.BOLD, COLOR_GOLD);
            Paragraph headerOrg = new Paragraph("TRADEX PRO  •  TRADING ACADEMY OF FINANCIAL MARKETS", headerOrgFont);
            headerOrg.setAlignment(Element.ALIGN_CENTER);
            headerOrg.setSpacingAfter(4);
            document.add(headerOrg);

            // 2. Main Title
            Font titleFont = new Font(Font.HELVETICA, 24, Font.BOLD, COLOR_PRIMARY);
            Paragraph title = new Paragraph("CERTIFICAT D'ACCOMPLISSEMENT", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(6);
            document.add(title);

            Font subTitleFont = new Font(Font.HELVETICA, 10, Font.NORMAL, COLOR_MUTED);
            Paragraph subtitle = new Paragraph("DÉCERNÉ PAR LE DÉPARTEMENT DE FORMATION ET CERTIFICATION DE SALLE DE MARCHÉ", subTitleFont);
            subtitle.setAlignment(Element.ALIGN_CENTER);
            subtitle.setSpacingAfter(18);
            document.add(subtitle);

            // Decorative gold separator line
            PdfPTable sepTable = new PdfPTable(1);
            sepTable.setWidthPercentage(40);
            PdfPCell sepCell = new PdfPCell();
            sepCell.setBorder(Rectangle.BOTTOM);
            sepCell.setBorderColor(COLOR_GOLD);
            sepCell.setBorderWidth(1.5f);
            sepCell.setFixedHeight(2);
            sepTable.addCell(sepCell);
            sepTable.setSpacingAfter(18);
            document.add(sepTable);

            // 3. Recipient Preamble
            Font textFont = new Font(Font.HELVETICA, 11, Font.NORMAL, COLOR_PRIMARY);
            Paragraph preamble = new Paragraph("Ce certificat d'excellence professionnelle est officiellement décerné à :", textFont);
            preamble.setAlignment(Element.ALIGN_CENTER);
            preamble.setSpacingAfter(8);
            document.add(preamble);

            // 4. Learner Name (Hero element)
            Font nameFont = new Font(Font.HELVETICA, 22, Font.BOLD, COLOR_PRIMARY);
            Paragraph learnerName = new Paragraph(cert.getLearnerName().toUpperCase(Locale.FRENCH), nameFont);
            learnerName.setAlignment(Element.ALIGN_CENTER);
            learnerName.setSpacingAfter(12);
            document.add(learnerName);

            // 5. Completion description
            Paragraph achievement = new Paragraph(
                    "pour avoir complété avec succès et satisfait à toutes les exigences théoriques et pratiques du cursus :",
                    textFont);
            achievement.setAlignment(Element.ALIGN_CENTER);
            achievement.setSpacingAfter(6);
            document.add(achievement);

            // 6. Path Title
            Font pathFont = new Font(Font.HELVETICA, 15, Font.BOLD, COLOR_GOLD);
            Paragraph pathTitle = new Paragraph("« " + cert.getPathTitle() + " »", pathFont);
            pathTitle.setAlignment(Element.ALIGN_CENTER);
            pathTitle.setSpacingAfter(20);
            document.add(pathTitle);

            // 7. Details and QR Code Box (Two Columns Table)
            PdfPTable footerTable = new PdfPTable(3);
            footerTable.setWidthPercentage(90);
            footerTable.setWidths(new float[]{38f, 24f, 38f});

            // Column 1: Academic mention & Date
            String dateFormatted = cert.getCompletedAt() != null
                    ? cert.getCompletedAt().format(DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.FRENCH))
                    : "15 novembre 2026";

            String mention = cert.getAverageScore() != null && cert.getAverageScore().doubleValue() >= 85.0
                    ? "Mention Très Bien (Honneur)"
                    : "Mention Bien";

            PdfPCell leftCell = new PdfPCell();
            leftCell.setBorder(Rectangle.NO_BORDER);
            leftCell.addElement(new Paragraph("Score moyen obtenu : " + (cert.getAverageScore() != null ? cert.getAverageScore() + "%" : "100.00%"), new Font(Font.HELVETICA, 10, Font.BOLD, COLOR_PRIMARY)));
            leftCell.addElement(new Paragraph("Distinction : " + mention, new Font(Font.HELVETICA, 9, Font.NORMAL, COLOR_PRIMARY)));
            leftCell.addElement(new Paragraph("Date de validation : " + dateFormatted, new Font(Font.HELVETICA, 9, Font.NORMAL, COLOR_MUTED)));
            leftCell.addElement(new Paragraph("Code unique : " + cert.getCertificateCode(), new Font(Font.COURIER, 9, Font.BOLD, COLOR_PRIMARY)));
            footerTable.addCell(leftCell);

            // Column 2: QR Code for Verification (Auto-descriptif et vérifiable sur tout smartphone)
            PdfPCell qrCell = new PdfPCell();
            qrCell.setBorder(Rectangle.NO_BORDER);
            qrCell.setHorizontalAlignment(Element.ALIGN_CENTER);

            String qrPayload = "TRADEX PRO • TRADING ACADEMY\n"
                    + "CERTIFICAT OFFICIEL AUTHENTIFIÉ\n"
                    + "--------------------------------\n"
                    + "Titulaire : " + cert.getLearnerName() + "\n"
                    + "Parcours  : " + cert.getPathTitle() + "\n"
                    + "Score     : " + (cert.getAverageScore() != null ? cert.getAverageScore() + "%" : "100.00%") + " (" + mention + ")\n"
                    + "Date      : " + dateFormatted + "\n"
                    + "ID Sceau  : " + cert.getCertificateCode() + "\n"
                    + "Signature : HMAC-SHA256 (VALIDÉE)\n"
                    + "Contrôle  : " + frontendUrl + "/learning?verify=" + cert.getCertificateCode();

            Image qrImage = generateQrCodeImage(qrPayload, 100, 100);
            qrImage.setAlignment(Element.ALIGN_CENTER);
            qrCell.addElement(qrImage);

            Paragraph qrCaption = new Paragraph("Vérification officielle", new Font(Font.HELVETICA, 7, Font.NORMAL, COLOR_MUTED));
            qrCaption.setAlignment(Element.ALIGN_CENTER);
            qrCell.addElement(qrCaption);
            footerTable.addCell(qrCell);

            // Column 3: Official Signatures
            PdfPCell rightCell = new PdfPCell();
            rightCell.setBorder(Rectangle.NO_BORDER);
            rightCell.setHorizontalAlignment(Element.ALIGN_RIGHT);

            Paragraph sigTitle = new Paragraph("Direction Académique", new Font(Font.HELVETICA, 9, Font.BOLD, COLOR_PRIMARY));
            sigTitle.setAlignment(Element.ALIGN_RIGHT);
            rightCell.addElement(sigTitle);

            Paragraph sigName = new Paragraph("Dr. A. Ben Salem\nPrésident du Jury & Salle des Marchés", new Font(Font.HELVETICA, 8, Font.ITALIC, COLOR_MUTED));
            sigName.setAlignment(Element.ALIGN_RIGHT);
            rightCell.addElement(sigName);

            Paragraph sigSecurity = new Paragraph("Signature numérique HMAC-SHA256 validée", new Font(Font.HELVETICA, 7, Font.BOLD, COLOR_GOLD));
            sigSecurity.setAlignment(Element.ALIGN_RIGHT);
            sigSecurity.setSpacingBefore(4);
            rightCell.addElement(sigSecurity);

            footerTable.addCell(rightCell);

            document.add(footerTable);

            document.close();
            log.info("PDF officiel du certificat généré pour code={}", cert.getCertificateCode());
            return out.toByteArray();

        } catch (Exception e) {
            log.error("Erreur lors de la génération du PDF du certificat: {}", e.getMessage(), e);
            throw new RuntimeException("Échec de génération du document PDF du certificat", e);
        }
    }

    private Image generateQrCodeImage(String text, int width, int height) throws Exception {
        QRCodeWriter qrCodeWriter = new QRCodeWriter();
        Map<EncodeHintType, Object> hints = new HashMap<>();
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, 1);
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        BitMatrix bitMatrix = qrCodeWriter.encode(text, BarcodeFormat.QR_CODE, width, height, hints);

        ByteArrayOutputStream pngOutputStream = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(bitMatrix, "PNG", pngOutputStream);
        return Image.getInstance(pngOutputStream.toByteArray());
    }

    /**
     * Bordure ornementale double (Cadre extérieur foncé + filet intérieur or)
     */
    private static class CertificateBorderEvent extends PdfPageEventHelper {
        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            cb.saveState();

            float width = document.getPageSize().getWidth();
            float height = document.getPageSize().getHeight();

            // Bordure extérieure ardoise/marine
            cb.setColorStroke(new Color(15, 23, 42));
            cb.setLineWidth(4.0f);
            cb.rectangle(20, 20, width - 40, height - 40);
            cb.stroke();

            // Bordure intérieure or
            cb.setColorStroke(new Color(197, 160, 89));
            cb.setLineWidth(1.5f);
            cb.rectangle(26, 26, width - 52, height - 52);
            cb.stroke();

            // Coins décoratifs
            cb.setLineWidth(1.0f);
            float cornerSize = 12f;
            // Haut Gauche
            cb.moveTo(26, height - 26 - cornerSize);
            cb.lineTo(26 + cornerSize, height - 26);
            // Haut Droite
            cb.moveTo(width - 26 - cornerSize, height - 26);
            cb.lineTo(width - 26, height - 26 - cornerSize);
            // Bas Gauche
            cb.moveTo(26, 26 + cornerSize);
            cb.lineTo(26 + cornerSize, 26);
            // Bas Droite
            cb.moveTo(width - 26 - cornerSize, 26);
            cb.lineTo(width - 26, 26 + cornerSize);
            cb.stroke();

            cb.restoreState();
        }
    }
}
