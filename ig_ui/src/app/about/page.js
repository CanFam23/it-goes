import Image from "next/image";
import Link from "next/link";
import { FaYoutube } from "react-icons/fa";
import Title from "@/components/Title";
import ErrorMessage from "@/components/ErrorMessage";
import SocialLinkList from "@/components/SocialLinkList";
import { getPeople } from "@/lib/getPeople.mjs";
import { metadata } from "@/app/layout";

export function generateMetadata() {
  return {
    title: "About",
    description: metadata.description,
  };
}

const card = "bg-background w-full p-5 rounded-m shadow-lg";

export default async function AboutPage() {
  let people = null;
  try {
    people = await getPeople();
  } catch {
    // The group intro still renders; only the people list shows the error.
  }

  return (
    <section className="w-full">
      <Title title="About" />
      <Image
        src="/images/group_pic.jpg"
        alt="The It Goes group"
        width={1200}
        height={600}
        className="block mx-auto w-full md:max-w-4/5 shadow-md"
      />
      <div className={`${card} mt-10 flex flex-col gap-4 text-center`}>
        <p>
          We ski. Sometimes it goes. Sometimes it doesn&apos;t.  Sometimes, it ends up here.
        </p>
        <p>
          <Link href="/trips" className="underline">Trips</Link>,{" "}
          <Link href="/map" className="underline">routes</Link>,{" "}
          <Link href="/gallery" className="underline">photos</Link>, and a count of days skied.
        </p>
        <a
          href="https://www.youtube.com/itgoesproductions"
          target="_blank"
          rel="noopener noreferrer"
          className="flex items-center gap-2 self-center hover:underline"
        >
          <FaYoutube size={28} />
          <span>Watch our videos on YouTube: It Goes Productions</span>
        </a>
      </div>

      <Title title="Us" />
      {people === null ? (
        <ErrorMessage message="Unable to load people. Please try again shortly." />
      ) : people.length === 0 ? (
        <p className={`${card} text-center`}>No one is listed here yet.</p>
      ) : (
        <div className="flex flex-col gap-8">
          {people.map((person, i) => (
            <article key={`${i}-${person.name}`} className={`${card} flex flex-col sm:flex-row gap-5 items-center`}>
              <div className="w-full sm:w-60 shrink-0 flex justify-center">
                {person.photoUrl ? (
                  <Image
                    src={person.photoUrl}
                    alt={person.name}
                    width={240}
                    height={180}
                    className="w-full max-w-60 aspect-[4/3] object-cover shadow-md"
                  />
                ) : (
                  <div aria-hidden="true" className="w-full max-w-60 aspect-[4/3] bg-gray-200 shadow-md" />
                )}
              </div>
              <div className="flex flex-col items-center sm:items-start gap-3">
                <h3 className="font-bold text-xl">{person.name}</h3>
                <SocialLinkList name={person.name} links={person.links} />
              </div>
            </article>
          ))}
        </div>
      )}
    </section>
  );
}
