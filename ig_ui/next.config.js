// Next.js proxy so i dont have to hardcode localhost in all api requests
const BACKEND_URL = process.env.BACKEND_URL || "http://localhost:8080";

const isDev = process.env.NODE_ENV !== "production";
// Public image host (CloudFront). Must match the API's images.base-url.
const CLOUDFRONT = (process.env.IMAGES_BASE_URL || "https://d1dzvxab0ym7or.cloudfront.net").replace(/\/+$/, "");
const CLOUDFRONT_HOST = new URL(CLOUDFRONT).hostname;

// Enforced in dev so violations break loudly (and show in every browser's console);
// report-only in prod until we're confident, then switch prod to "Content-Security-Policy" too.
// 'unsafe-inline' scripts are needed for Next's inline bootstrap without a per-request nonce;
// 'unsafe-eval' is only needed by the dev server (React Refresh).
const csp = [
  "default-src 'self'",
  `script-src 'self' 'unsafe-inline'${isDev ? " 'unsafe-eval'" : ""}`,
  "style-src 'self' 'unsafe-inline'",
  `img-src 'self' data: blob: ${CLOUDFRONT} https://*.mapbox.com`,
  "font-src 'self' data:",
  // Mapbox tiles/styles/telemetry, and direct browser PUTs to S3 presigned URLs
  `connect-src 'self' https://*.mapbox.com https://events.mapbox.com https://*.amazonaws.com${isDev ? " ws:" : ""}`,
  "worker-src 'self' blob:",
  "child-src blob:",
  "object-src 'none'",
  "base-uri 'self'",
  "form-action 'self'",
  "frame-ancestors 'none'",
].join("; ");

const securityHeaders = [
  { key: isDev ? "Content-Security-Policy" : "Content-Security-Policy-Report-Only", value: csp },
  { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
  { key: "X-Content-Type-Options", value: "nosniff" },
  { key: "X-Frame-Options", value: "DENY" },
];

module.exports = {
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
