import type { Metadata } from "next";
import Link from "next/link";
import Account from "@/components/Account";
import "./globals.css";

export const metadata: Metadata = { title: "JobRadar VN | Việc làm IT", description: "Tìm việc làm IT cho thực tập sinh và người mới đi làm tại Việt Nam." };

export default function Layout({ children }: { children: React.ReactNode }) {
  return <html lang="vi"><body>
    <header><div className="bar">
      <Link className="brand" href="/"><i aria-hidden="true"/>JobRadar <small>VN</small></Link>
      <nav aria-label="Điều hướng chính"><Link href="/">Tìm việc</Link><Link href="/saved">Tin đã lưu</Link>
        <Link href="/cv">CV của tôi</Link><Link href="/matches">Việc phù hợp</Link><Account/></nav>
    </div></header>
    <main>{children}</main>
  </body></html>;
}
