/** Constants shared by web and mobile. Keep in step with the backend (`PageQuery`, `BusinessTime`, `RequestIdFilter`). */
export const PAGE_SIZE_DEFAULT = 20;
export const PAGE_SIZE_MAX = 100;
export const BUSINESS_TIME_ZONE = 'Asia/Kolkata';
export const CURRENCY = 'INR';
export const SUPPORTED_LANGUAGES = ['en', 'hi', 'mr'] as const;
export type LanguageCode = (typeof SUPPORTED_LANGUAGES)[number];
/** F-012 AC-10.1: a payments file covers at most this many days from its first to its last (backend `hsp.export.max-days.payments`). */
export const PAYMENTS_EXPORT_MAX_DAYS = 366;
export const REQUEST_ID_HEADER = 'X-Request-Id';

/** F-010: the notification Categories of Phase 1 (labels `notificationCategory.<CODE>`); a feature with a new Category adds it here. */
export const NOTIFICATION_CATEGORIES = [
  'ACCOUNT',
  'COMMITTEE_ALERTS',
  'BILLS_PAYMENTS',
  'NOTICES',
  'COMPLAINTS',
] as const;
export type NotificationCategoryCode = (typeof NOTIFICATION_CATEGORIES)[number];

/** F-010: the Notification types that exist in Phase 1 (labels `notificationType.<CODE>`); the log filter lists them. A feature with a new type adds it here. */
export const NOTIFICATION_TYPES = [
  'BILL_ISSUED',
  'CHARGE_ISSUED',
  'PAYMENT_RECORDED',
  'PAYMENT_REVERSED',
  'DUES_REMINDER',
  'DUES_DUE_SOON',
  'DUES_OVERDUE',
  'BILL_RUN_FAILED',
  'EXPENSE_APPROVAL_NEEDED',
  'EXPENSE_DECIDED',
  'EXPENSE_APPROVAL_SWITCHED',
  'NOTICE_PUBLISHED',
  'NOTICE_URGENT',
  'COMPLAINT_RAISED',
  'COMPLAINT_ASSIGNED',
  'COMPLAINT_STATUS_CHANGED',
  'COMPLAINT_COMMENT_ADDED',
  'COMPLAINT_SLA_DUE',
  'COMPLAINT_OVERDUE_SUMMARY',
  'EMAIL_CONFIRMATION_CODE',
  'EMAIL_CHANGE_CODE_CURRENT',
  'EMAIL_CHANGE_CODE_NEW',
  'LOGIN_EMAIL_CHANGED_OLD',
  'LOGIN_EMAIL_CHANGED_NEW',
  'LOGIN_EMAIL_CHANGED',
  'COMMITTEE_LOGIN_CHANGED',
  'TEST_NOTIFICATION',
] as const;
export type NotificationTypeCode = (typeof NOTIFICATION_TYPES)[number];

/** F-010: the Delivery statuses of the log filter (labels `deliveryStatus.<CODE>`). */
export const DELIVERY_STATUSES = ['QUEUED', 'HELD', 'SENT', 'FAILED', 'SKIPPED'] as const;
export type DeliveryStatusCode = (typeof DELIVERY_STATUSES)[number];

/** F-008: the fixed list of notice categories in the order of BR-7 (backend `NoticeCategory`, labels `noticeCategory.<CODE>`). */
export const NOTICE_CATEGORIES = [
  'GENERAL',
  'MAINTENANCE_REPAIRS',
  'WATER_ELECTRICITY',
  'SECURITY_SAFETY',
  'MEETINGS',
  'EVENTS_FESTIVALS',
  'RULES_REMINDERS',
  'NEWS',
  'OTHER',
] as const;
export type NoticeCategoryName = (typeof NOTICE_CATEGORIES)[number];

/** F-008: what the committee sees as the status of a notice (backend `NoticeState`, labels `noticeState.<CODE>`). */
export const NOTICE_STATES = ['DRAFT', 'PUBLISHED', 'EXPIRED', 'WITHDRAWN'] as const;
export type NoticeStateName = (typeof NOTICE_STATES)[number];

/** F-009: the fixed list of complaint categories in the order of BR-11 (backend `ComplaintCategory`, labels `complaintCategory.<CODE>`). */
export const COMPLAINT_CATEGORIES = [
  'WATER_PLUMBING',
  'ELECTRICITY',
  'LIFT',
  'SECURITY_SAFETY',
  'CLEANING_GARBAGE',
  'PARKING',
  'COMMON_AMENITIES',
  'NOISE_NUISANCE',
  'PEST_CONTROL',
  'BUILDING_REPAIRS',
  'OTHER',
] as const;
export type ComplaintCategoryName = (typeof COMPLAINT_CATEGORIES)[number];

/** F-009: the statuses in the order a complaint goes through them (backend `ComplaintStatus`, labels `complaintStatus.<CODE>`). */
export const COMPLAINT_STATUSES = ['OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED'] as const;
export type ComplaintStatusName = (typeof COMPLAINT_STATUSES)[number];

/** F-009: what "My complaints" can show (backend `MyComplaintsShown`); the first one is shown at the start. */
export const MY_COMPLAINTS_SHOWN = ['NOT_CLOSED', 'CLOSED', 'ALL'] as const;

/** F-009: the rating filter of "All complaints" (backend `HandlerListQuery.Rating`): 1 or 2 stars, 3, 4 or 5, not rated. */
export const COMPLAINT_RATING_FILTERS = ['LOW', 'MID', 'HIGH', 'NONE'] as const;

/** The filter of "All complaints" each number above the list stands for: the list then shows exactly that many (F-009 AC-6.4). */
export const COMPLAINT_FIGURE_FILTERS = {
  open: { status: 'OPEN' },
  inProgress: { status: 'IN_PROGRESS' },
  resolved: { status: 'RESOLVED' },
  pastTarget: { pastTarget: 'true' },
  unassigned: { assigned: 'NONE' },
} as const;

/** F-005: how long the oldest due of a flat is overdue, the four rows of the dashboard and the filter of the dues list (labels `dues.bands.<CODE>`). */
export const DUES_BANDS = ['D1_30', 'D31_60', 'D61_90', 'OVER_90'] as const;

export * from './dashboardLinks';
