import Image from "next/image";
import Link from "next/link";
import { FaInstagram, FaTiktok, FaYoutube } from "react-icons/fa";
import Title from "@/components/Title";
import { metadata } from "@/app/layout";

export function generateMetadata() {
  return {
    title: "About",
    description: metadata.description,
  };
}

const icons = { Instagram: FaInstagram, TikTok: FaTiktok };

// Hardcoded for now; editable links and profile photos will replace this list.
// TODO: add each person's photo (put it in public/images and set `photo`).
const people = [
  {
    name: "Nick", photo: null,
    links: [{ platform: "Instagram", handle: "nick.clouse", url: "https://www.instagram.com/nick.clouse" }],
  },
  {
    name: "Connor", photo: null,
    links: [{ platform: "Instagram", handle: "connor.marland", url: "https://www.instagram.com/connor.marland" }],
  },
  {
    name: "Jake", photo: null,
    links: [
      { platform: "Instagram", handle: "sweatskis", url: "https://www.instagram.com/sweatskis" },
      { platform: "TikTok", handle: "sweatskis", url: "https://www.tiktok.com/@bubblebutt69" },
    ],
  },
];

const card = "bg-background w-full p-5 rounded-m shadow-lg";

export default function AboutPage() {
  return (
    <section className="w-full">
      <Title title="About" />
      <Image
        src="/images/group_pic.jpg"
        alt="The It Goes crew"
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
      <div className="flex flex-col gap-8">
        {people.map((person) => (
          <article key={person.name} className={`${card} flex flex-col sm:flex-row gap-5 items-center`}>
            <div className="w-full sm:w-60 shrink-0 flex justify-center">
              {person.photo ? (
                <Image
                  src={person.photo}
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
              {person.links.map(({ platform, handle, url }) => {
                const Icon = icons[platform];
                return (
                  <a
                    key={url}
                    href={url}
                    target="_blank"
                    rel="noopener noreferrer"
                    aria-label={`${person.name} on ${platform}`}
                    className="flex items-center gap-2 hover:underline"
                  >
                    <Icon size={28} />
                    <span className="text-sm">{handle}</span>
                  </a>
                );
              })}
            </div>
          </article>
        ))}
      </div>
    </section>
  );
}
