import Link from "next/link";

export const metadata = { title: "Page not found" };

export default function NotFound() {
  return (
    <section className="w-full max-w-2xl mx-auto self-start text-center bg-background p-8 md:p-12 shadow-lg">
      <p className="font-anon text-sm font-bold uppercase tracking-widest text-amber-700">404</p>
      <h1 className="mt-2 font-anon text-4xl sm:text-5xl font-black">That didn&apos;t go.</h1>
      <p className="my-6 text-lg">This page doesn&apos;t exist. The link may be old, or the address mistyped.</p>
      <div className="flex flex-wrap justify-center gap-3">
        <Link href="/" className="btn inline-block">Home</Link>
        <Link href="/trips" className="btn inline-block">Browse trips</Link>
      </div>
    </section>
  );
}
