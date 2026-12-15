import { Button } from '../Button';

export function Pagination({
  page,
  pageSize,
  total,
  onPage,
  onPageSize,
}: {
  page: number;
  pageSize: number;
  total: number;
  onPage: (page: number) => void;
  onPageSize?: (size: number) => void;
}) {
  return (
    <div className="pagination">
      {onPageSize && (
        <label>
          Rows per page
          <select value={pageSize} onChange={(e) => onPageSize(Number(e.target.value))}>
            <option value={20}>20 per page</option>
            <option value={50}>50 per page</option>
          </select>
        </label>
      )}
      <p>
        {page > 0 && page * pageSize >= total
          ? `Requested page ${page + 1} · ${total} ${total === 1 ? 'record' : 'records'}`
          : `Page ${page + 1} of ${Math.max(1, Math.ceil(total / pageSize))} · ${total} ${total === 1 ? 'record' : 'records'}`}
      </p>
      <Button variant="quiet" disabled={!page} onClick={() => onPage(Math.max(0, page - 1))}>
        Previous
      </Button>
      <Button
        variant="quiet"
        disabled={(page + 1) * pageSize >= total}
        onClick={() => onPage(page + 1)}
      >
        Next
      </Button>
    </div>
  );
}
