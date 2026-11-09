import type { Metadata } from "next";
import { Navbar } from "@/components/marketing/navbar";
import { Guide } from "@/components/marketing/guide";
import { Footer } from "@/components/marketing/footer";
import { getMessages } from "@/lib/i18n/server";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.guide.metaTitle, description: t.guide.metaDescription };
}

export default function GuidePage() {
  return (
    <>
      <Navbar />
      <main>
        <Guide />
      </main>
      <Footer />
    </>
  );
}
