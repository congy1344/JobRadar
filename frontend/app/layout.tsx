import type { Metadata } from "next";
import Link from "next/link";
import { JetBrains_Mono, Space_Grotesk } from "next/font/google";
import Account from "@/components/Account";
import NavLink from "@/components/NavLink";
import "./globals.css";

const ui = Space_Grotesk({ subsets: ["latin", "vietnamese"], weight: ["500", "700"], variable: "--font-ui" });
const data = JetBrains_Mono({ subsets: ["latin", "vietnamese"], variable: "--font-data" });

export const metadata: Metadata = { title: "JobRadar VN | Việc làm IT", description: "Tìm việc làm IT cho thực tập sinh và người mới đi làm tại Việt Nam." };

export default function Layout({ children }: { children: React.ReactNode }) {
  return <html lang="vi" className={`${ui.variable} ${data.variable}`}><body>
    <header><div className="bar">
      <Link className="brand" href="/"><i aria-hidden="true"/>JobRadar <small>VN</small></Link>
      <nav aria-label="Điều hướng chính"><NavLink href="/">Tìm việc</NavLink><NavLink href="/saved">Tin đã lưu</NavLink>
        <NavLink href="/cv">CV của tôi</NavLink><NavLink href="/matches">Việc phù hợp</NavLink><Account/></nav>
    </div></header>
    <main>{children}</main>
  </body></html>;
}
