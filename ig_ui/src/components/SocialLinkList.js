import { FaInstagram, FaTiktok, FaYoutube } from "react-icons/fa";
import { platformLabel } from "@/lib/socialLinks.mjs";

const icons = { INSTAGRAM: FaInstagram, TIKTOK: FaTiktok, YOUTUBE: FaYoutube };

/** A person's social links as icon + handle, the way the About page shows them. */
export default function SocialLinkList({ name, links }) {
  return links.map(({ platform, handle, url }) => {
    const Icon = icons[platform];
    return (
      <a
        key={platform}
        href={url}
        target="_blank"
        rel="noopener noreferrer"
        aria-label={`${name} on ${platformLabel(platform)}`}
        className="flex items-center gap-2 hover:underline"
      >
        {Icon && <Icon size={28} />}
        <span className="text-sm [overflow-wrap:anywhere]">{handle}</span>
      </a>
    );
  });
}
