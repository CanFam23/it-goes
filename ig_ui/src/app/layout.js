import { anonymousPro, inter } from "./ui/fonts";
import "./globals.css";
import Navbar from "../components/Navbar";
import Footer from "../components/Footer";
import { getCurrentUser } from "@/lib/auth";
import { SITE_DESCRIPTION, SITE_NAME, siteUrl } from "@/lib/site.mjs";

export const metadata = {
  // Makes relative link-preview and canonical URLs absolute.
  metadataBase: new URL(siteUrl()),
  title: {
    template: `%s | ${SITE_NAME}`,
    default: SITE_NAME,
  },
  description: SITE_DESCRIPTION,
  // Link previews (iMessage, Slack, social). Trip pages override these with the trip's own.
  openGraph: {
    siteName: SITE_NAME,
    type: "website",
    locale: "en_US",
    images: [{ url: "/images/group_pic.jpg", width: 2048, height: 1152 }],
  },
  twitter: { card: "summary_large_image" },
  keywords: [
    "Ski Blog",
    "Ski",
    "Blog",
    "Snow",
    "Powder",
    "Backcountry",
    "Backcountry Skiing",
  ],
  authors: [
    { name: "Nick Clouse", url: "https://nickclouse.com" },
    { name: "Jake Sweatland" },
    { name: "Connor Marland" },
  ],
  creator: "Nick Clouse",
  publisher: "Nick Clouse",
};

const links = {
  About: "/about",
  Trips: "/trips",
  Map: "/map",
  Gallery: "/gallery",
  "Log in": "/login",
};

const loggedInLinks = {
  About: "/about",
  Trips: "/trips",
  Map: "/map",
  Gallery: "/gallery",
  Post: "/post/day",
  Profile: "/profile",
  "Log out": "/logout",
};

export default async function RootLayout({ children }) {
  const user = await getCurrentUser();

  return (
    <html lang="en" className={`${inter.variable} ${anonymousPro.variable}`}>
      <head>
        <meta name="viewport" content="width=device-width, initial-scale=1.0" />
      </head>
      <body className="font-inter antialiased bg-[url('/topography.svg')] bg-repeat flex min-h-dvh flex-col">
        <Navbar links={user ? loggedInLinks : links} />
        <main className="flex grow my-10 mx-10 sm:mx-20 lg:mx-30">
          {/*<p className="h-lvh"></p>*/}
          {children}
        </main>
        <Footer />
      </body>
    </html>
  );
}
