package sn.parkimarket.common.pdf;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.io.ByteArrayOutputStream;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import sn.parkimarket.common.time.BusinessTime;

/** Document PDF simple (A4, titres, lignes, tableaux) pour les reçus et les relevés. */
public final class PdfSheet {

    private static final Font TITLE = new Font(Font.HELVETICA, 16, Font.BOLD);
    private static final Font HEADING = new Font(Font.HELVETICA, 11, Font.BOLD);
    private static final Font TEXT = new Font(Font.HELVETICA, 9);
    private static final Font STRONG = new Font(Font.HELVETICA, 9, Font.BOLD);

    private final ByteArrayOutputStream output = new ByteArrayOutputStream();
    private final Document document;

    private PdfSheet(boolean landscape, String title) {
        document = new Document(landscape ? PageSize.A4.rotate() : PageSize.A4);
        PdfWriter.getInstance(document, output);
        document.addTitle(title);
        document.open();
        Paragraph brand = new Paragraph("ParkiMarket", HEADING);
        document.add(brand);
        Paragraph heading = new Paragraph(title, TITLE);
        heading.setSpacingAfter(10);
        document.add(heading);
    }

    public static PdfSheet portrait(String title) {
        return new PdfSheet(false, title);
    }

    public static PdfSheet landscape(String title) {
        return new PdfSheet(true, title);
    }

    public PdfSheet heading(String text) {
        Paragraph paragraph = new Paragraph(text, HEADING);
        paragraph.setSpacingBefore(10);
        paragraph.setSpacingAfter(4);
        document.add(paragraph);
        return this;
    }

    public PdfSheet text(String text) {
        document.add(new Paragraph(text, TEXT));
        return this;
    }

    /** Une ligne « libellé … valeur », la valeur alignée à droite. */
    public PdfSheet row(String label, String value) {
        PdfPTable table = new PdfPTable(new float[] {3, 2});
        table.setWidthPercentage(100);
        table.addCell(cell(label, TEXT, Element.ALIGN_LEFT, false));
        table.addCell(cell(value, STRONG, Element.ALIGN_RIGHT, false));
        document.add(table);
        return this;
    }

    public PdfSheet table(float[] widths, List<String> headers, List<List<String>> rows) {
        PdfPTable table = new PdfPTable(widths);
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        headers.forEach(header -> table.addCell(cell(header, STRONG, Element.ALIGN_LEFT, true)));
        rows.forEach(row -> row.forEach(value -> table.addCell(cell(value, TEXT, Element.ALIGN_LEFT, true))));
        document.add(table);
        return this;
    }

    public byte[] finish() {
        document.close();
        return output.toByteArray();
    }

    /** Montant en FCFA. L'espace des milliers est une espace insécable, présente dans la police standard. */
    public static String fcfa(long amount) {
        return NumberFormat.getIntegerInstance(Locale.FRANCE).format(amount).replace('\u202f', '\u00a0') + "\u00a0FCFA";
    }

    public static String day(Instant at) {
        return DateTimeFormatter.ofPattern("dd/MM/yyyy")
                .withZone(BusinessTime.ZONE)
                .format(at);
    }

    public static String dateTime(Instant at) {
        return DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
                .withZone(BusinessTime.ZONE)
                .format(at);
    }

    private static PdfPCell cell(String value, Font font, int alignment, boolean bordered) {
        PdfPCell cell = new PdfPCell(new Phrase(value == null ? "" : value, font));
        cell.setHorizontalAlignment(alignment);
        cell.setPadding(3);
        if (!bordered) {
            cell.setBorder(PdfPCell.NO_BORDER);
        }
        return cell;
    }
}
