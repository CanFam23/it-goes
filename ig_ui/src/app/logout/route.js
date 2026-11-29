import { NextResponse } from 'next/server';

// POST only: a GET (link prefetch, crawler, <img> on another site) must never end the session.
// Error responses carry a text body and Content-Type; an empty, untyped body makes Safari offer a download.
const textResponse = (body, status, headers = {}) =>
  new NextResponse(body, { status, headers: { 'content-type': 'text/plain; charset=utf-8', ...headers } });

export function GET() {
  return textResponse('Method not allowed. Use the Log out button.', 405, { allow: 'POST' });
}

export async function POST(request) {
  // Reject cross-site form posts. Browsers send Origin on POST; compare its host with the host the
  // browser addressed (X-Forwarded-Host behind a load balancer), not request.url, which may be internal.
  const origin = request.headers.get('origin');
  const host = request.headers.get('x-forwarded-host') ?? request.headers.get('host');
  // "null" comes from sandboxed frames, which another site can create, so it's rejected too.
  if (origin && host && (origin === 'null' || new URL(origin).host !== host)) {
    return textResponse('Forbidden', 403);
  }

  // 303 so the browser follows with GET / (a 307 would repeat the POST). Build the target from the
  // browser-facing host and scheme so a load balancer's internal address never leaks into Location.
  const proto = request.headers.get('x-forwarded-proto')?.split(',')[0].trim()
    ?? new URL(request.url).protocol.replace(':', '');
  const home = host ? new URL('/', `${proto}://${host}`) : new URL('/', request.url);
  const res = NextResponse.redirect(home, 303);
  res.cookies.delete('token');
  return res;
}
