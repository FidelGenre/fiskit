import type { Metadata } from "next";
import { Navbar } from "@/components/marketing/navbar";
import { NoCodeGuide } from "@/components/marketing/no-code-guide";
import { Footer } from "@/components/marketing/footer";
import { getMessages } from "@/lib/i18n/server";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.guideNoCode.metaTitle, description: t.guideNoCode.metaDescription };
}

export default function NoCodeGuidePage() {
  return (
    <>
      <Navbar />
      <main>
        <NoCodeGuide />
      </main>
      <Footer />
    </>
  );
}
