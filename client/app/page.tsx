import type { Metadata } from "next";
import { Navbar } from "@/components/marketing/navbar";
import { Hero } from "@/components/marketing/hero";
import { HowItWorks, Comparison, Faq, Features, FinalCta, Pricing } from "@/components/marketing/sections";
import { Footer } from "@/components/marketing/footer";
import { PRODUCT_NAME } from "@/lib/brand";

export const metadata: Metadata = {
  title: { absolute: `${PRODUCT_NAME} · Facturación electrónica con una llamada` },
  description:
    "API REST para emitir facturas electrónicas de ARCA con JSON: firma, tickets de WSAA, numeración y reintentos resueltos.",
};

export default function Landing() {
  return (
    <>
      <Navbar />
      <main>
        <Hero />
        <Comparison />
        <Features />
        <HowItWorks />
        <Pricing />
        <Faq />
        <FinalCta />
      </main>
      <Footer />
    </>
  );
}
