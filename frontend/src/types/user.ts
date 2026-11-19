import type { UserRole } from './auth';

export interface UserSummary {
  id: number;
  fullName: string;
  email: string;
  departmentName: string;
}

export interface UserResponse {
  id: number;
  fullName: string;
  email: string;
  role: UserRole;
  enabled: boolean;
  departmentName: string;
  ticketLimit: number | null;
  timeLimitHours: number | null;
}

export interface UserCreateRequest {
  fullName: string;
  email: string;
  password: string;
  role: UserRole;
  departmentId: number;
}

export interface UserLimitsRequest {
  ticketLimit: number;
  timeLimitHours: number;
}

export interface UserUpdateRequest {
  fullName?: string;
  email?: string;
  role?: UserRole;
  enabled?: boolean;
  departmentId?: number;
}

export interface UserPasswordChangeRequest {
  currentPassword: string;
  newPassword: string;
}

export interface DepartmentResponse {
  id: number;
  name: string;
}