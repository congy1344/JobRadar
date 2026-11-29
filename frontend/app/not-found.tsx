import Link from "next/link";

export default function NotFound() {
  return <section className="panel missing"><strong>404</strong><h1>Không tìm thấy trang</h1><p>Tin tuyển dụng hoặc trang này không tồn tại.</p><Link href="/">Quay lại tìm việc</Link></section>;
}
