// Next.js proxy so i dont have to hardcode localhost in all api requests
const BACKEND_URL = process.env.BACKEND_URL || "http://localhost:8080";

const isDev = process.env.NODE_ENV !== "production";
// Public image host (CloudFront). Must match the API's images.base-url.
const CLOUDFRONT = (process.env.IMAGES_BASE_URL || "https://d1dzvxab0ym7or.cloudfront.net").replace(/\/+$/, "");
const CLOUDFRONT_HOST = new URL(CLOUDFRONT).hostname;
// Browser PUTs to presigned upload URLs go straight to this bucket (virtual-hosted style).
// Must match the API's images.bucket / images.region.
const S3_ORIGIN = `https://${process.env.IMAGES_BUCKET || "it-goes"}.s3.${process.env.IMAGES_REGION || "us-east-2"}.amazonaws.com`;

// Enforced in dev and prod. (Report-only gave Safari no protection, since it ignores report-only
// without a report-to directive.)
// 'unsafe-inline' scripts are needed for Next's inline bootstrap without a per-request nonce;
// 'unsafe-eval' is only needed by the dev server (React Refresh).
const csp = [
  "default-src 'self'",
  `script-src 'self' 'unsafe-inline'${isDev ? " 'unsafe-eval'" : ""}`,
  "style-src 'self' 'unsafe-inline'",
  `img-src 'self' data: blob: ${CLOUDFRONT} https://*.mapbox.com`,
  "font-src 'self' data:",
  // Mapbox tiles/styles/telemetry, and direct browser PUTs to S3 presigned URLs
  `connect-src 'self' https://*.mapbox.com https://events.mapbox.com ${S3_ORIGIN}${isDev ? " ws:" : ""}`,
  "worker-src 'self' blob:",
  "child-src blob:",
  "object-src 'none'",
  "base-uri 'self'",
  "form-action 'self'",
  "frame-ancestors 'none'",
].join("; ");

const securityHeaders = [
  { key: "Content-Security-Policy", value: csp },
  { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
  { key: "X-Content-Type-Options", value: "nosniff" },
  { key: "X-Frame-Options", value: "DENY" },
];

module.exports = {
  // Self-contained server bundle for the Docker image (ig_ui/Dockerfile sets NEXT_OUTPUT).
  // Left off elsewhere so `next start` and the smoke test work as before.
  ...(process.env.NEXT_OUTPUT === "standalone" ? { output: "standalone" } : {}),
  // The smoke test builds into its own folder so it never clobbers a running `next dev` (.next).
  distDir: process.env.NEXT_DIST_DIR || ".next",
  async rewrites() {
    return [{source: "/api/:path*", destination: `${BACKEND_URL}/api/:path*`}];
  },
  async headers() {
    // Pages only; proxied /api responses keep the backend's own headers.
    return [{ source: "/((?!api/).*)", headers: securityHeaders }];
  },
  images: {
    remotePatterns: [
      {
        protocol: 'https',
        hostname: CLOUDFRONT_HOST,
        pathname: '/**',
      },
    ],
  },
};
