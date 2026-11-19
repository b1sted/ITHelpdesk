import { client } from './client';
import type { PageResponse } from '../types/page';
import type {
  MessageResponse,
  TicketCreateRequest,
  TicketDeadlineExtensionRequest,
  TicketResponse,
  TicketScope,
  TicketStatus,
  TicketStatusChangeRequest,
} from '../types/ticket';

export interface TicketListParams {
  status?: TicketStatus;
  scope?: TicketScope;
  page?: number;
  size?: number;
}

export async function createTicket(data: TicketCreateRequest): Promise<TicketResponse> {
  const response = await client.post<TicketResponse>('/tickets', data);
  return response.data;
}

export async function getTickets(
  params: TicketListParams = {},
): Promise<PageResponse<TicketResponse>> {
  const response = await client.get<PageResponse<TicketResponse>>('/tickets', { params });
  return response.data;
}

export async function getTicket(id: number): Promise<TicketResponse> {
  const response = await client.get<TicketResponse>(`/tickets/${id}`);
  return response.data;
}

export async function assignTicket(id: number): Promise<TicketResponse> {
  const response = await client.patch<TicketResponse>(`/tickets/${id}/assign`);
  return response.data;
}

export async function changeTicketStatus(
  id: number,
  data: TicketStatusChangeRequest,
): Promise<TicketResponse> {
  const response = await client.patch<TicketResponse>(`/tickets/${id}/status`, data);
  return response.data;
}

export async function extendTicketDeadline(
  id: number,
  data: TicketDeadlineExtensionRequest,
): Promise<TicketResponse> {
  const response = await client.patch<TicketResponse>(`/tickets/${id}/deadline`, data);
  return response.data;
}

export async function addMessage(id: number, text: string): Promise<MessageResponse> {
  const response = await client.post<MessageResponse>(`/tickets/${id}/messages`, { text });
  return response.data;
}

export async function getCategories(): Promise<{ id: number; name: string }[]> {
  const response = await client.get<{ id: number; name: string }[]>('/categories');
  return response.data;
}