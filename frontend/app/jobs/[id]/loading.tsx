import SlowLoadHint from "@/components/SlowLoadHint";

export default function Loading() {
  return <div className="stack">
    <SlowLoadHint />
    <div className="bento" aria-hidden="true">
      <div className="glass skeleton overview"/>
      <div className="glass skeleton"/>
      <div className="glass skeleton"/>
      <div className="glass skeleton description"/>
    </div>
  </div>;
}
