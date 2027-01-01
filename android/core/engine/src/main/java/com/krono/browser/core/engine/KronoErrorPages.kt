package com.krono.browser.core.engine

import android.net.Uri
import org.mozilla.geckoview.WebRequestError

/**
 * Generates sleek, self-contained, Carbon Graphite + Chrono Amber HTML error pages
 * returned directly from GeckoSession.NavigationDelegate.onLoadError().
 * All dynamic values are strictly escaped to prevent XSS.
 */
object KronoErrorPages {

    private data class ErrorMeta(
        val badge: String,
        val title: String,
        val description: String,
        val hint: String,
    )

    fun buildErrorDataUri(
        failedUrl: String?,
        error: WebRequestError,
        isOffline: Boolean,
        isCaptivePortal: Boolean,
    ): String {
        val safeTargetUrl = failedUrl?.takeIf { it.isNotBlank() } ?: ""
        val meta = describeError(error, isOffline, isCaptivePortal)
        val escapedUrl = escapeHtml(safeTargetUrl)
        val escapedJsUrl = escapeJsString(safeTargetUrl)
        val hostLabel = runCatching {
            Uri.parse(safeTargetUrl).host?.takeIf { it.isNotBlank() } ?: safeTargetUrl
        }.getOrDefault(safeTargetUrl)
        val escapedHost = escapeHtml(hostLabel.take(90))
        val escapedCode = escapeHtml(errorCodeLabel(error))

        val captiveActionHtml = if (isCaptivePortal) {
            """<a class="btn btn-amber" href="krono://captive-portal">Se connecter au Wi-Fi</a>"""
        } else {
            ""
        }

        val retryActionHtml = if (safeTargetUrl.isNotBlank() && !isCaptivePortal) {
            """<button class="btn btn-amber" onclick="retryPage()">Réessayer</button>"""
        } else if (safeTargetUrl.isNotBlank()) {
            """<button class="btn btn-secondary" onclick="retryPage()">Réessayer</button>"""
        } else {
            ""
        }

        val html = """
            <!DOCTYPE html>
            <html lang="fr">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no" />
              <title>${escapeHtml(meta.title)} — Krono</title>
              <style>
                :root {
                  --bg: #0B0C0E;
                  --surface: #14161A;
                  --border: rgba(255,255,255,0.09);
                  --ink: #F4F4F5;
                  --muted: #9CA3AF;
                  --amber: #F59E0B;
                  --amber-dim: rgba(245,158,11,0.14);
                  --danger: #F97316;
                }
                * { box-sizing: border-box; }
                html, body {
                  margin: 0; padding: 0; width: 100%; min-height: 100vh;
                  background: var(--bg); color: var(--ink);
                  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
                  display: flex; align-items: center; justify-content: center;
                }
                .card {
                  width: calc(100% - 36px); max-width: 440px;
                  background: var(--surface);
                  border: 1px solid var(--border);
                  border-radius: 18px;
                  padding: 26px 22px;
                  box-shadow: 0 20px 50px rgba(0,0,0,0.45);
                }
                .badge {
                  display: inline-flex; align-items: center; gap: 6px;
                  font-size: 11px; font-weight: 700; letter-spacing: 0.04em;
                  text-transform: uppercase;
                  color: var(--amber); background: var(--amber-dim);
                  border: 1px solid rgba(245,158,11,0.28);
                  padding: 4px 10px; border-radius: 999px;
                  margin-bottom: 14px;
                }
                h1 {
                  font-size: 20px; line-height: 1.25; margin: 0 0 10px 0;
                  font-weight: 700; color: var(--ink);
                }
                p {
                  font-size: 14px; line-height: 1.5; margin: 0 0 10px 0;
                  color: var(--muted);
                }
                .hint {
                  font-size: 12.5px; color: #D1D5DB;
                  background: rgba(255,255,255,0.03);
                  border: 1px solid var(--border);
                  border-radius: 12px;
                  padding: 10px 12px; margin: 14px 0 16px 0;
                }
                .meta {
                  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
                  font-size: 11.5px; color: #6B7280;
                  word-break: break-all; margin-bottom: 18px;
                }
                .actions {
                  display: flex; flex-wrap: wrap; gap: 10px;
                }
                .btn {
                  appearance: none; border: none; text-decoration: none;
                  display: inline-flex; align-items: center; justify-content: center;
                  padding: 11px 16px; border-radius: 12px;
                  font-size: 13.5px; font-weight: 600; cursor: pointer;
                  flex: 1 1 auto; min-width: 115px;
                }
                .btn-amber {
                  background: var(--amber); color: #111318;
                }
                .btn-secondary {
                  background: rgba(255,255,255,0.06);
                  color: var(--ink); border: 1px solid var(--border);
                }
                .url-full { display: none; margin-top: 6px; font-size: 11px; color: #6B7280; word-break: break-all; }
              </style>
            </head>
            <body>
              <div class="card">
                <div class="badge">${escapeHtml(meta.badge)}</div>
                <h1>${escapeHtml(meta.title)}</h1>
                <p>${escapeHtml(meta.description)}</p>
                <div class="hint">${escapeHtml(meta.hint)}</div>
                <div class="meta">${escapedHost} · $escapedCode</div>
                <div class="actions">
                  $captiveActionHtml
                  $retryActionHtml
                  <a class="btn btn-secondary" href="krono://start">Accueil</a>
                </div>
                <div class="url-full">$escapedUrl</div>
              </div>
              <script>
                function retryPage() {
                  var target = "$escapedJsUrl";
                  if (target) { window.location.replace(target); }
                  else { window.location.reload(); }
                }
              </script>
            </body>
            </html>
        """.trimIndent()

        return "data:text/html;charset=utf-8," + Uri.encode(html)
    }

    private fun describeError(
        error: WebRequestError,
        isOffline: Boolean,
        isCaptivePortal: Boolean,
    ): ErrorMeta {
        if (isCaptivePortal) {
            return ErrorMeta(
                badge = "Portail captif",
                title = "Authentification Wi-Fi requise",
                description = "Le réseau Wi-Fi actuel redirige le trafic vers une page de connexion.",
                hint = "Appuie sur « Se connecter au Wi-Fi » pour ouvrir le portail officiel du réseau, puis reviens sur ta page.",
            )
        }
        if (isOffline || error.code == WebRequestError.ERROR_OFFLINE) {
            return ErrorMeta(
                badge = "Hors ligne",
                title = "Connexion internet absente",
                description = "Ton appareil ne semble pas connecté à internet pour le moment.",
                hint = "Vérifie le Wi-Fi, les données mobiles ou le mode avion, puis réessaie.",
            )
        }
        if (error.category == WebRequestError.ERROR_CATEGORY_SECURITY) {
            return ErrorMeta(
                badge = "Sécurité SSL",
                title = "Connexion non sécurisée",
                description = "Le certificat de sécurité du site n’a pas pu être vérifié.",
                hint = "Si tu es sur un Wi-Fi public, il s’agit peut-être d’un portail captif. Vérifie aussi la date/heure du téléphone ou ton VPN.",
            )
        }
        return when (error.code) {
            WebRequestError.ERROR_UNKNOWN_HOST -> ErrorMeta(
                badge = "DNS",
                title = "Adresse introuvable",
                description = "Impossible de trouver le serveur correspondant à cette adresse.",
                hint = "Vérifie l’orthographe de l’URL, change de DNS ou désactive temporairement ton VPN.",
            )
            WebRequestError.ERROR_NET_TIMEOUT -> ErrorMeta(
                badge = "Délai dépassé",
                title = "Le site met trop de temps à répondre",
                description = "La connexion a expiré avant de recevoir une réponse du serveur.",
                hint = "La connexion est peut-être instable ou le serveur est surchargé. Réessaie dans un instant.",
            )
            WebRequestError.ERROR_NET_RESET,
            WebRequestError.ERROR_NET_INTERRUPT,
            WebRequestError.ERROR_CONNECTION_REFUSED,
            -> ErrorMeta(
                badge = "Connexion interrompue",
                title = "Connexion coupée",
                description = "La communication avec le serveur a été interrompue ou refusée.",
                hint = "Le réseau ou un VPN a peut-être coupé la requête. Appuie sur « Réessayer ».",
            )
            WebRequestError.ERROR_REDIRECT_LOOP -> ErrorMeta(
                badge = "Redirection",
                title = "Boucle de redirection détectée",
                description = "Ce site se redirige indéfiniment vers lui-même.",
                hint = "Essaie d’effacer les cookies de ce site dans les paramètres ou de revenir à l’accueil.",
            )
            WebRequestError.ERROR_PROXY_CONNECTION_REFUSED,
            WebRequestError.ERROR_UNKNOWN_PROXY_HOST,
            -> ErrorMeta(
                badge = "Proxy",
                title = "Serveur proxy inaccessible",
                description = "La connexion via le proxy configuré a échoué.",
                hint = "Vérifie ton proxy ou VPN avant de relancer le chargement.",
            )
            WebRequestError.ERROR_MALFORMED_URI,
            WebRequestError.ERROR_UNKNOWN_PROTOCOL,
            -> ErrorMeta(
                badge = "URL invalide",
                title = "Lien non reconnu",
                description = "L’adresse demandée utilise un format ou un protocole non pris en charge.",
                hint = "Vérifie que l’adresse commence par https:// ou reviens à l’accueil.",
            )
            else -> ErrorMeta(
                badge = "Erreur réseau",
                title = "Impossible d’ouvrir cette page",
                description = "Une erreur est survenue lors du chargement de la ressource.",
                hint = "Vérifie ta connexion internet ou réessaie dans quelques secondes.",
            )
        }
    }

    private fun errorCodeLabel(error: WebRequestError): String = when (error.code) {
        WebRequestError.ERROR_OFFLINE -> "ERROR_OFFLINE"
        WebRequestError.ERROR_UNKNOWN_HOST -> "ERROR_UNKNOWN_HOST"
        WebRequestError.ERROR_NET_TIMEOUT -> "ERROR_NET_TIMEOUT"
        WebRequestError.ERROR_NET_RESET -> "ERROR_NET_RESET"
        WebRequestError.ERROR_NET_INTERRUPT -> "ERROR_NET_INTERRUPT"
        WebRequestError.ERROR_CONNECTION_REFUSED -> "ERROR_CONNECTION_REFUSED"
        WebRequestError.ERROR_REDIRECT_LOOP -> "ERROR_REDIRECT_LOOP"
        WebRequestError.ERROR_PROXY_CONNECTION_REFUSED -> "ERROR_PROXY_REFUSED"
        WebRequestError.ERROR_UNKNOWN_PROXY_HOST -> "ERROR_UNKNOWN_PROXY"
        WebRequestError.ERROR_MALFORMED_URI -> "ERROR_MALFORMED_URI"
        WebRequestError.ERROR_UNKNOWN_PROTOCOL -> "ERROR_UNKNOWN_PROTOCOL"
        else -> "CODE_${error.code}"
    }

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun escapeJsString(raw: String): String = raw
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("'", "\\'")
        .replace("\n", "")
        .replace("\r", "")
        .replace("</", "<\\/")
}
