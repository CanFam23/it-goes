import { siteUrl } from "@/lib/site.mjs";

// Rendered per request so it uses the server's SITE_URL, not the build machine's.
export const dynamic = "force-dynamic";

export default function robots() {
  return {
    // Private pages also send noindex; /api is JSON, not pages.
    rules: { userAgent: "*", allow: "/", disallow: ["/api/"] },
    sitemap: `${siteUrl()}/sitemap.xml`,
  };
}
