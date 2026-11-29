import { FaYoutube } from "react-icons/fa";

const START_YEAR = 2025;

export default function Footer() {
  const year = new Date().getFullYear();
  return (
    <footer className="bg-background py-10 [margin-top:20vh] flex flex-col items-center gap-4 text-sm">
      <a
        href="https://www.youtube.com/itgoesproductions"
        target="_blank"
        rel="noopener noreferrer"
        aria-label="It Goes Productions on YouTube"
        className="hover:scale-110 transition-transform"
      >
        <FaYoutube size={32} />
      </a>
      <div className="text-nowrap">
        © {year > START_YEAR ? `${START_YEAR}–${year}` : START_YEAR} Nick Clouse
      </div>
    </footer>
  )
}
