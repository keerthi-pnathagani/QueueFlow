package com.queueflow.mail;

import org.springframework.web.util.HtmlUtils;

import java.util.List;

/**
 * Minimal, dependency-free HTML email builder. Uses table layout and inline styles so it renders in every mail
 * client. All dynamic text must pass through {@link #esc(String)}.
 */
public final class EmailTemplates {

    private static final String BRAND = "#1554d1";

    private EmailTemplates() {
    }

    public static String esc(String s) {
        return s == null ? "" : HtmlUtils.htmlEscape(s);
    }

    /** Wraps content in the standard QueueFlow layout. */
    public static String layout(String preheader, String heading, String bodyHtml, String footerNote) {
        return """
                <!doctype html>
                <html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"></head>
                <body style="margin:0;padding:0;background:#f4f6fb;font-family:Segoe UI,Roboto,Helvetica,Arial,sans-serif;color:#1f2937;">
                <span style="display:none;max-height:0;overflow:hidden;opacity:0;">%s</span>
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="background:#f4f6fb;padding:24px 12px;">
                <tr><td align="center">
                  <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:600px;background:#ffffff;border-radius:12px;overflow:hidden;border:1px solid #e5e8f0;">
                    <tr><td style="background:%s;padding:18px 28px;color:#ffffff;font-size:20px;font-weight:700;">QueueFlow</td></tr>
                    <tr><td style="padding:28px;">
                      <h1 style="margin:0 0 16px;font-size:22px;line-height:1.3;color:#111827;">%s</h1>
                      %s
                    </td></tr>
                    <tr><td style="padding:16px 28px;background:#f9fafb;border-top:1px solid #e5e8f0;font-size:12px;color:#6b7280;line-height:1.5;">
                      %s
                    </td></tr>
                  </table>
                </td></tr>
                </table>
                </body></html>
                """.formatted(esc(preheader), BRAND, esc(heading), bodyHtml, footerNote);
    }

    public static String p(String html) {
        return "<p style=\"margin:0 0 14px;font-size:15px;line-height:1.6;\">" + html + "</p>";
    }

    public static String button(String label, String url) {
        return """
                <table role="presentation" cellpadding="0" cellspacing="0" style="margin:8px 0 18px;"><tr>
                <td style="background:%s;border-radius:8px;"><a href="%s" style="display:inline-block;padding:12px 22px;color:#ffffff;text-decoration:none;font-weight:600;font-size:15px;">%s</a></td>
                </tr></table>
                """.formatted(BRAND, esc(url), esc(label));
    }

    /** Large highlighted token number. */
    public static String token(String token, String caption) {
        return """
                <div style="text-align:center;margin:6px 0 20px;padding:18px;border-radius:10px;background:#f0f5ff;border:1px solid #c7d7fe;">
                  <div style="font-size:13px;color:#4b5563;">%s</div>
                  <div style="font-size:40px;font-weight:800;letter-spacing:2px;color:%s;">%s</div>
                </div>
                """.formatted(esc(caption), BRAND, esc(token));
    }

    public static String callout(String html, String color) {
        return "<div style=\"margin:0 0 16px;padding:14px 16px;border-radius:8px;border-left:4px solid " + color
                + ";background:#fafafa;font-size:14px;line-height:1.6;\">" + html + "</div>";
    }

    /** Two-column key/value table. Values are escaped. */
    public static String details(List<String[]> rows) {
        StringBuilder sb = new StringBuilder(
                "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:0 0 18px;font-size:14px;border-collapse:collapse;\">");
        for (String[] r : rows) {
            sb.append("<tr><td style=\"padding:8px 10px;border-bottom:1px solid #eef0f4;color:#6b7280;width:40%;\">")
                    .append(esc(r[0])).append("</td><td style=\"padding:8px 10px;border-bottom:1px solid #eef0f4;font-weight:600;\">")
                    .append(esc(r[1])).append("</td></tr>");
        }
        return sb.append("</table>").toString();
    }

    /** Table with a header row. Cells are escaped. */
    public static String table(List<String> headers, List<List<String>> rows) {
        StringBuilder sb = new StringBuilder(
                "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:0 0 18px;font-size:13px;border-collapse:collapse;\"><tr>");
        headers.forEach(h -> sb.append("<th align=\"left\" style=\"padding:8px;background:#f3f4f6;border-bottom:1px solid #e5e7eb;\">")
                .append(esc(h)).append("</th>"));
        sb.append("</tr>");
        for (List<String> row : rows) {
            sb.append("<tr>");
            row.forEach(c -> sb.append("<td style=\"padding:8px;border-bottom:1px solid #f0f0f0;\">").append(esc(c)).append("</td>"));
            sb.append("</tr>");
        }
        return sb.append("</table>").toString();
    }

    public static String footer(String appUrl, boolean preferenceManaged) {
        String base = "This is an automated message from QueueFlow. Please do not reply.";
        return preferenceManaged
                ? base + " You can turn off notification emails in <a href=\"" + esc(appUrl) + "/profile\" style=\"color:" + BRAND + ";\">your profile</a>."
                : base + " This is an account or security email and is always sent.";
    }
}
