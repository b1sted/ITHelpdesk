import type { UserSummary } from './user';

export type TicketStatus = 'NEW' | 'IN_PROGRESS' | 'WAITING_USER' | 'ANSWERED' | 'RESOLVED' | 'CLOSED';
export type TicketScope = 'ALL' | 'ACTIVE' | 'ARCHIVE';

export interface MessageResponse {
  id: number;
  text: string;
  createdAt: string;
  ticketId: number;
  author: UserSummary;
}

export interface TicketDeadlineExtensionResponse {
  id: number;
  hours: number;
  reason: string;
  createdAt: string;
  createdBy: UserSummary;
}

export interface TicketReopeningResponse {
  id: number;
  reason: string;
  createdAt: string;
  reopenedBy: UserSummary;
}

export interface TicketClosureResponse {
  id: number;
  reason: string;
  createdAt: string;
  closedBy: UserSummary;
}

export interface TicketResponse {
  id: number;
  title: string;
  description: string;
  status: TicketStatus;
  createdAt: string;
  creator: UserSummary;
  assignee: UserSummary | null;
  categoryName: string;
  overdue: boolean;
  dueAt: string;
  resolvedAt: string | null;
  closedAt: string | null;
  extensionHours: number;
  deadlineExtensions: TicketDeadlineExtensionResponse[];
  reopenings: TicketReopeningResponse[];
  messages: MessageResponse[];
  closure: TicketClosureResponse | null;
}

export interface TicketDeadlineExtensionRequest {
  hours: number;
  reason: string;
}

export interface TicketCreateRequest {
  title: string;
  description: string;
  categoryId: number;
}

export interface TicketStatusChangeRequest {
  status: TicketStatus;
  reason?: string;
}

export interface CategoryResponse {
  id: number;
  name: string;
}

export type TicketRequestType = 'RELEASE' | 'REASSIGN';
export type TicketRequestStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED';

export interface TicketRequestResponse {
  id: number;
  type: TicketRequestType;
  status: TicketRequestStatus;
  reason: string;
  decisionComment: string | null;
  createdAt: string;
  decidedAt: string | null;
  ticketId: number;
  requester: UserSummary;
  targetAssignee: UserSummary | null;
  decidedBy: UserSummary | null;
}

export interface TicketRequestCreateRequest {
  type: TicketRequestType;
  reason: string;
  targetAssigneeId?: number;
}

export interface TicketRequestDecisionRequest {
  status: Exclude<TicketRequestStatus, 'PENDING' | 'CANCELLED'>;
  comment?: string;
  targetAssigneeId?: number;
}

export interface AgentStatisticsResponse {
  agentId: number;
  fullName: string;
  email: string;
  departmentName: string;
  ticketLimit: number | null;
  timeLimitHours: number | null;
  totalAssigned: number;
  activeTickets: number;
  resolvedTickets: number;
  closedTickets: number;
  overdueTickets: number;
}

export interface SupportSettingsResponse {
  autoCloseResolvedHours: number;
}

export type StatisticsGranularity = 'MONTH' | 'YEAR';

export interface PeriodBucketResponse {
  label: string;
  created: number;
  resolved: number;
  closed: number;
}

export interface PeriodStatisticsResponse {
  granularity: StatisticsGranularity;
  buckets: PeriodBucketResponse[];
  totalCreated: number;
  totalResolved: number;
  totalClosed: number;
  averageResolutionHours: number;
}
