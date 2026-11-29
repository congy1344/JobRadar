export default function Loading() {
  return <div className="search-layout" aria-hidden="true">
    <div className="glass skeleton"/>
    <div className="skeleton-results">
      {Array.from({ length: 4 }, (_, index) => <div className="glass skeleton" key={index}/>)}
    </div>
  </div>;
}
