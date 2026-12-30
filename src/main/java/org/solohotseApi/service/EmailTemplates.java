package org.solohotseApi.service;

import org.springframework.web.util.HtmlUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

public final class EmailTemplates {
    private EmailTemplates() {}
    private static String e(String s) { return HtmlUtils.htmlEscape(s == null ? "" : s); }

    private static String layout(String titre, String corps) {
        return """
            <!doctype html><html><body style="margin:0;background:#f4f4f5;font-family:Arial,sans-serif;color:#18181b">
            <table role="presentation" width="100%" cellpadding="0" cellspacing="0"><tr><td align="center" style="padding:24px">
            <table role="presentation" width="520" cellpadding="0" cellspacing="0" style="background:#fff;border-radius:8px;padding:28px">
            <tr><td><p style="margin:0 0 4px;font-size:12px;letter-spacing:2px;color:#71717a">SOLOHOTSE</p>
            <h1 style="margin:0 0 16px;font-size:20px">{{titre}}</h1>{{corps}}
            <p style="margin:24px 0 0;font-size:12px;color:#71717a">Si vous n'êtes pas à l'origine de cette demande, ignorez ce message.</p>
            </td></tr></table></td></tr></table></body></html>"""
                .replace("{{titre}}", e(titre)).replace("{{corps}}", corps);
    }

    public static String code(String nom, String code) {
        return layout("Votre code de connexion", "<p>Bonjour " + e(nom) + ",</p>"
                + "<p style=\"font-size:32px;letter-spacing:8px;font-weight:bold;margin:16px 0\">" + e(code) + "</p>"
                + "<p>Ce code est valable 10 minutes.</p>");
    }

    public record Ligne(String titre, String licence, BigDecimal prix) {}

    public static String commandePayee(String nom, String ref, List<Ligne> lignes, BigDecimal total, String devise, String lien) {
        StringBuilder sb = new StringBuilder("<p>Merci " + e(nom) + ", votre paiement est confirmé.</p>"
                + "<table width=\"100%\" style=\"border-collapse:collapse;font-size:14px\">");
        for (Ligne l : lignes)
            sb.append("<tr><td style=\"padding:6px 0;border-bottom:1px solid #e4e4e7\">").append(e(l.titre()))
                    .append(" <span style=\"color:#71717a\">(").append(e(l.licence())).append(")</span></td>")
                    .append("<td align=\"right\" style=\"border-bottom:1px solid #e4e4e7\">").append(money(l.prix(), devise)).append("</td></tr>");
        sb.append("</table><p><b>Total : ").append(money(total, devise)).append("</b> · Réf. ").append(e(ref)).append("</p>")
                .append("<p><a href=\"").append(e(lien)).append("\" style=\"background:#18181b;color:#fff;padding:10px 18px;border-radius:6px;text-decoration:none\">Télécharger mes fichiers</a></p>");
        return layout("Commande confirmée", sb.toString());
    }

    public static String paiementEchoue(String nom, String ref, String lien) {
        return layout("Paiement non abouti", "<p>Bonjour " + e(nom) + ", le paiement de la commande " + e(ref)
                + " n'a pas abouti. Rien n'a été débité.</p><p><a href=\"" + e(lien) + "\">Réessayer</a></p>");
    }

    public static String reset(String nom, String lien) {
        return layout("Nouveau mot de passe", "<p>Bonjour " + e(nom) + ",</p><p><a href=\"" + e(lien)
                + "\">Choisir un nouveau mot de passe</a> (valable 1 heure).</p>");
    }

    private static String money(BigDecimal v, String d) { return e(String.format(Locale.FRANCE, "%,.2f %s", v, d)); }
}
