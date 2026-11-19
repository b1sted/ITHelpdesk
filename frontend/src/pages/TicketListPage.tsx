import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ChevronLeft, ChevronRight, Plus, TriangleAlert } from 'lucide-react';
import { getTickets, type TicketListParams } from '../api/ticketsApi';
import { StatusBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import type { PageResponse } from '../types/page';
import type { TicketResponse, TicketStatus } from '../types/ticket';
import { formatDateOnly } from '../utils/formatDate';

type Filter = 'ALL' | 'ACTIVE' | 'ARCHIVE' | TicketStatus;

const PAGE_SIZE = 20;

const agentFilters: { key: Filter; label: string }[] = [
  { key: 'ALL', label: 'Все' },
  { key: 'NEW', label: 'Новые' },
  { key: 'IN_PROGRESS', label: 'В работе' },
  { key: 'WAITING_USER', label: 'Ждёт ответа' },
  { key: 'ANSWERED', label: 'Дан ответ' },
  { key: 'RESOLVED', label: 'Решённые' },
  { key: 'ARCHIVE', label: 'Архив' },
];

const employeeFilters: { key: Filter; label: string }[] = [
  { key: 'ACTIVE', label: 'Активные' },
  { key: 'ARCHIVE', label: 'Архив' },
];

function toParams(filter: Filter, page: number): TicketListParams {
  if (filter === 'ACTIVE') {
    return { scope: 'ACTIVE', page, size: PAGE_SIZE };
  }
  if (filter === 'ARCHIVE') {
    return { scope: 'ARCHIVE', page, size: PAGE_SIZE };
  }
  if (filter === 'ALL') {
    return { page, size: PAGE_SIZE };
  }
  return { status: filter, page, size: PAGE_SIZE };
}

export function TicketListPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const canSeeAllTickets =
    user?.role === 'AGENT' || user?.role === 'MANAGER' || user?.role === 'ADMIN';
  const canSeeOverdue = canSeeAllTickets;
  const [data, setData] = useState<PageResponse<TicketResponse> | null>(null);
  const [filter, setFilter] = useState<Filter>(canSeeAllTickets ? 'ALL' : 'ACTIVE');
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const filters = canSeeAllTickets ? agentFilters : employeeFilters;
  const tickets = data?.content ?? [];

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError('');
    getTickets(toParams(filter, page))
      .then((response) => {
        if (!cancelled) {
          setData(response);
        }
      })
      .catch(() => {
        if (!cancelled) {
          setError('Не удалось загрузить список заявок');
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [filter, page]);

  const selectFilter = (next: Filter) => {
    setFilter(next);
    setPage(0);
  };

  return (
    <div className="mx-auto max-w-6xl px-4 py-6">
      <div className="mb-4 flex items-center justify-between">
        <h1 className="text-xl font-semibold text-slate-800">Заявки</h1>
        {user?.role === 'EMPLOYEE' && (
          <Link
            to="/tickets/new"
            className="flex items-center gap-1 rounded-md bg-emerald-600 px-3 py-2 text-sm font-medium text-white transition hover:bg-emerald-700"
          >
            <Plus className="h-4 w-4" />
            Создать заявку
          </Link>
        )}
      </div>

      <div className="mb-4 flex gap-2">
        {filters.map((f) => (
          <button
            key={f.key}
            onClick={() => selectFilter(f.key)}
            className={`rounded-full px-4 py-1.5 text-sm font-medium transition ${
              filter === f.key
                ? 'bg-slate-800 text-white'
                : 'bg-white text-slate-600 hover:bg-slate-100'
            }`}
          >
            {f.label}
          </button>
        ))}
      </div>

      {error && <p className="mb-4 text-sm text-red-600">{error}</p>}

      {loading ? (
        <p className="py-8 text-center text-sm text-slate-400">Загрузка...</p>
      ) : tickets.length === 0 ? (
        <p className="py-8 text-center text-sm text-slate-400">Заявок нет.</p>
      ) : (
        <div className="overflow-hidden rounded-lg bg-white shadow">
          <table className="w-full text-left text-sm">
            <thead className="bg-slate-50 text-xs uppercase text-slate-500">
              <tr>
                <th className="px-4 py-3">№</th>
                <th className="px-4 py-3">Заголовок</th>
                <th className="px-4 py-3">Категория</th>
                <th className="px-4 py-3">Исполнитель</th>
                <th className="px-4 py-3">Статус</th>
                <th className="px-4 py-3">Создана</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {tickets.map((ticket) => {
                const highlightOverdue = canSeeOverdue && ticket.overdue;
                return (
                  <tr
                    key={ticket.id}
                    onClick={() => navigate(`/tickets/${ticket.id}`)}
                    className={`cursor-pointer transition ${
                      highlightOverdue ? 'bg-red-50 hover:bg-red-100' : 'hover:bg-slate-50'
                    }`}
                  >
                    <td className="px-4 py-3 font-medium text-emerald-700">#{ticket.id}</td>
                    <td className="px-4 py-3 text-slate-800">{ticket.title}</td>
                    <td className="px-4 py-3 text-slate-500">{ticket.categoryName}</td>
                    <td className="px-4 py-3 text-slate-500">
                      {ticket.assignee ? ticket.assignee.fullName : 'Не назначен'}
                    </td>
                    <td className="px-4 py-3">
                      <div className="flex flex-wrap items-center gap-1">
                        <StatusBadge status={ticket.status} />
                        {highlightOverdue && (
                          <span className="inline-flex items-center gap-1 rounded-full bg-red-100 px-2 py-0.5 text-xs font-medium text-red-700">
                            <TriangleAlert className="h-3 w-3" />
                            Просрочена
                          </span>
                        )}
                      </div>
                    </td>
                    <td className="px-4 py-3 text-slate-500">
                      {formatDateOnly(ticket.createdAt)}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {!loading && data && data.totalElements > 0 && (
        <div className="mt-4 flex flex-wrap items-center justify-between gap-3 text-sm text-slate-500">
          <span>
            Страница {data.page + 1} из {Math.max(data.totalPages, 1)} · всего{' '}
            {data.totalElements}
          </span>
          <div className="flex gap-2">
            <button
              type="button"
              onClick={() => setPage((current) => Math.max(current - 1, 0))}
              disabled={data.page <= 0}
              className="flex items-center gap-1 rounded-md border border-slate-300 bg-white px-3 py-1.5 font-medium text-slate-600 transition hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-50"
            >
              <ChevronLeft className="h-4 w-4" />
              Назад
            </button>
            <button
              type="button"
              onClick={() => setPage((current) => current + 1)}
              disabled={data.page + 1 >= data.totalPages}
              className="flex items-center gap-1 rounded-md border border-slate-300 bg-white px-3 py-1.5 font-medium text-slate-600 transition hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-50"
            >
              Вперёд
              <ChevronRight className="h-4 w-4" />
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
