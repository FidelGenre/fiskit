import type { Metadata } from "next";
import { Navbar } from "@/components/marketing/navbar";
import { Hero, HeroCode } from "@/components/marketing/hero";
import { HowItWorks, Faq, Features, FinalCta, Integrations, MercadoPago, Pricing } from "@/components/marketing/sections";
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
        <MercadoPago />
        <Integrations />
        <Features />
        {/* Everything for developers, together: the steps, the request and what it saves you */}
        <div id="developers" className="relative scroll-mt-20 overflow-hidden border-y border-border bg-surface/40 pb-12">
          <div className="pointer-events-none absolute inset-0 -z-10 bg-[radial-gradient(ellipse_60%_40%_at_50%_0%,rgb(57_135_229/0.14),transparent)]" aria-hidden />
          <HowItWorks />
          <HeroCode />
        </div>
        <Pricing />
        <Faq />
        <FinalCta />
      </main>
      <Footer />
    </>
  );
}
