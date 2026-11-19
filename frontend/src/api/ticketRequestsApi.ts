import { client } from './client';
import type { PageResponse } from '../types/page';
import type {
  TicketRequestCreateRequest,
  TicketRequestDecisionRequest,
  TicketRequestResponse,
  TicketRequestStatus,
} from '../types/ticket';

export async function createTicketRequest(
  ticketId: number,
  data: TicketRequestCreateRequest,
): Promise<TicketRequestResponse> {
  const response = await client.post<TicketRequestResponse>(`/tickets/${ticketId}/requests`, data);
  return response.data;
}

export async function getTicketRequests(ticketId: number): Promise<TicketRequestResponse[]> {
  const response = await client.get<TicketRequestResponse[]>(`/tickets/${ticketId}/requests`);
  return response.data;
}

export async function getTicketRequestsByStatus(
  status?: TicketRequestStatus,
  page = 0,
  size = 20,
): Promise<PageResponse<TicketRequestResponse>> {
  const response = await client.get<PageResponse<TicketRequestResponse>>('/requests', {
    params: { ...(status ? { status } : {}), page, size },
  });
  return response.data;
}

export async function decideTicketRequest(
  requestId: number,
  data: TicketRequestDecisionRequest,
): Promise<TicketRequestResponse> {
  const response = await client.patch<TicketRequestResponse>(
    `/requests/${requestId}/decision`,
    data,
  );
  return response.data;
}

export async function cancelTicketRequest(requestId: number): Promise<TicketRequestResponse> {
  const response = await client.patch<TicketRequestResponse>(`/requests/${requestId}/cancel`);
  return response.data;
}
