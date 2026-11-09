import type { Metadata } from "next";
import { Navbar } from "@/components/marketing/navbar";
import { Developers } from "@/components/marketing/developers";
import { Footer } from "@/components/marketing/footer";
import { getMessages } from "@/lib/i18n/server";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.developers.metaTitle, description: t.developers.metaDescription };
}

export default function DevelopersPage() {
  return (
    <>
      <Navbar />
      <main>
        <Developers />
      </main>
      <Footer />
    </>
  );
}
