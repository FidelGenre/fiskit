import type { Metadata } from "next";
import { Navbar } from "@/components/marketing/navbar";
import { Hero, HeroCode } from "@/components/marketing/hero";
import { HowItWorks, Comparison, Faq, Features, FinalCta, Integrations, MercadoPago, Pricing, WorksWith } from "@/components/marketing/sections";
import { Footer } from "@/components/marketing/footer";
import { PRODUCT_NAME } from "@/lib/brand";
import { getMessages } from "@/lib/i18n/server";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: { absolute: t.meta.landingTitle(PRODUCT_NAME) }, description: t.meta.landingDescription };
}

export default function Landing() {
  return (
    <>
      <Navbar />
      <main>
        <Hero />
        <WorksWith />
        <Integrations />
        <HeroCode />
        <Comparison />
        <Features />
        <MercadoPago />
        <HowItWorks />
        <Pricing />
        <Faq />
        <FinalCta />
      </main>
      <Footer />
    </>
  );
}
