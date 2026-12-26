import type { Metadata } from "next";
import Link from "next/link";
import { Be_Vietnam_Pro } from "next/font/google";
import Account from "@/components/Account";
import NavLink from "@/components/NavLink";
import "./globals.css";

const ui = Be_Vietnam_Pro({ subsets: ["latin", "vietnamese"], weight: ["400", "500", "600", "700"] });

export const metadata: Metadata = { title: "JobRadar VN | Việc làm IT", description: "Tìm việc làm IT cho thực tập sinh và người mới đi làm tại Việt Nam." };

export default function Layout({ children }: { children: React.ReactNode }) {
  return <html lang="vi" className={ui.className}><body>
    <a className="skip-link" href="#main">Chuyển đến nội dung chính</a>
    <header className="glass"><div className="bar">
      <Link className="brand" href="/"><i aria-hidden="true"/>JobRadar <small>VN</small></Link>
      <nav aria-label="Điều hướng chính"><NavLink href="/">Tìm việc</NavLink><NavLink href="/saved">Tin đã lưu</NavLink>
        <NavLink href="/cv">CV của tôi</NavLink><NavLink href="/matches">Việc phù hợp</NavLink><Account/></nav>
    </div></header>
    <main id="main">{children}</main>
    <footer className="site-footer">
      <div className="site-footer-inner">
        <span><span className="site-footer-brand">JobRadar VN</span> — Việc làm IT cho thực tập sinh &amp; fresher tại Việt Nam</span>
        <div className="site-footer-links">
          <Link href="/">Tìm việc</Link>
          <Link href="/cv">CV của tôi</Link>
          <Link href="/matches">Việc phù hợp</Link>
          <Link href="/saved">Tin đã lưu</Link>
        </div>
      </div>
      <p className="site-footer-wordmark" aria-hidden="true">JobRadar</p>
    </footer>
  </body></html>;
}
