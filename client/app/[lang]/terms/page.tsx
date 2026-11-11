import type { Metadata } from "next";
import { Navbar } from "@/components/marketing/navbar";
import { Footer } from "@/components/marketing/footer";
import { LegalPage } from "@/components/marketing/legal-page";
import { TERMS } from "@/lib/legal";
import { getLocale } from "@/lib/i18n/server";

export async function generateMetadata(): Promise<Metadata> {
  const document = TERMS[await getLocale()];
  return { title: document.title, description: document.description };
}

export default async function Page() {
  const document = TERMS[await getLocale()];
  return (
    <>
      <Navbar />
      <main>
        <LegalPage document={document} />
      </main>
      <Footer />
    </>
  );
}
