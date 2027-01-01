// 由 hvigor/generateSharedEnums.ts 根据 ffi_export.d.ts 生成，请勿手改。
import type * as Shared from '../../../cpp/types/libkn/ffi_export';

/** 共享层 ViewState 的原生枚举名。 */
export enum ViewState {
  Loading = 'Loading',
  Failure = 'Failure',
  Empty = 'Empty',
  Success = 'Success'
}

/** 按名称转换原生 ViewState，未知名称会抛出异常。 */
export function parseViewState(value: Shared.ViewState): ViewState;
/** null 和 undefined 均返回 null，默认展示值由调用方决定。 */
export function parseViewState(value: Shared.ViewState | null | undefined): ViewState | null;
export function parseViewState(value: Shared.ViewState | null | undefined): ViewState | null {
  return value == null ? null : readEnumName(ViewState, value.name, 'ViewState');
}

/** 共享层 TagError 的原生枚举名。 */
export enum TagError {
  InvalidName = 'InvalidName',
  NameConflict = 'NameConflict',
  MissingTag = 'MissingTag',
  MissingNote = 'MissingNote',
  CountChanged = 'CountChanged',
  WriteFailed = 'WriteFailed'
}

/** 按名称转换原生 TagError，未知名称会抛出异常。 */
export function parseTagError(value: Shared.TagError): TagError;
/** null 和 undefined 均返回 null，默认展示值由调用方决定。 */
export function parseTagError(value: Shared.TagError | null | undefined): TagError | null;
export function parseTagError(value: Shared.TagError | null | undefined): TagError | null {
  return value == null ? null : readEnumName(TagError, value.name, 'TagError');
}

/** 共享层 TagDialogKind 的原生枚举名。 */
export enum TagDialogKind {
  Rename = 'Rename',
  Delete = 'Delete'
}

/** 按名称转换原生 TagDialogKind，未知名称会抛出异常。 */
export function parseTagDialogKind(value: Shared.TagDialogKind): TagDialogKind;
/** null 和 undefined 均返回 null，默认展示值由调用方决定。 */
export function parseTagDialogKind(value: Shared.TagDialogKind | null | undefined): TagDialogKind | null;
export function parseTagDialogKind(value: Shared.TagDialogKind | null | undefined): TagDialogKind | null {
  return value == null ? null : readEnumName(TagDialogKind, value.name, 'TagDialogKind');
}

/** 共享层 SearchPeriod 的原生枚举名。 */
export enum SearchPeriod {
  All = 'All',
  Today = 'Today',
  LastWeek = 'LastWeek',
  LastMonth = 'LastMonth',
  Custom = 'Custom'
}

/** 按名称转换原生 SearchPeriod，未知名称会抛出异常。 */
export function parseSearchPeriod(value: Shared.SearchPeriod): SearchPeriod;
/** null 和 undefined 均返回 null，默认展示值由调用方决定。 */
export function parseSearchPeriod(value: Shared.SearchPeriod | null | undefined): SearchPeriod | null;
export function parseSearchPeriod(value: Shared.SearchPeriod | null | undefined): SearchPeriod | null {
  return value == null ? null : readEnumName(SearchPeriod, value.name, 'SearchPeriod');
}

/** 共享层 DeleteAccountStep 的原生枚举名。 */
export enum DeleteAccountStep {
  ConfirmImpact = 'ConfirmImpact',
  VerifyEmail = 'VerifyEmail',
  RetryCleanup = 'RetryCleanup',
  LocalCleanupRetry = 'LocalCleanupRetry'
}

/** 按名称转换原生 DeleteAccountStep，未知名称会抛出异常。 */
export function parseDeleteAccountStep(value: Shared.DeleteAccountStep): DeleteAccountStep;
/** null 和 undefined 均返回 null，默认展示值由调用方决定。 */
export function parseDeleteAccountStep(value: Shared.DeleteAccountStep | null | undefined): DeleteAccountStep | null;
export function parseDeleteAccountStep(value: Shared.DeleteAccountStep | null | undefined): DeleteAccountStep | null {
  return value == null ? null : readEnumName(DeleteAccountStep, value.name, 'DeleteAccountStep');
}

/** 共享层 DeleteAccountError 的原生枚举名。 */
export enum DeleteAccountError {
  SendCodeFailed = 'SendCodeFailed',
  CodeInvalid = 'CodeInvalid',
  CodeExpired = 'CodeExpired',
  RemoteFailed = 'RemoteFailed',
  CleanupInterrupted = 'CleanupInterrupted',
  LocalCleanupFailed = 'LocalCleanupFailed'
}

/** 按名称转换原生 DeleteAccountError，未知名称会抛出异常。 */
export function parseDeleteAccountError(value: Shared.DeleteAccountError): DeleteAccountError;
/** null 和 undefined 均返回 null，默认展示值由调用方决定。 */
export function parseDeleteAccountError(value: Shared.DeleteAccountError | null | undefined): DeleteAccountError | null;
export function parseDeleteAccountError(value: Shared.DeleteAccountError | null | undefined): DeleteAccountError | null {
  return value == null ? null : readEnumName(DeleteAccountError, value.name, 'DeleteAccountError');
}

/** 共享层 ProfileSyncStatus 的原生枚举名。 */
export enum ProfileSyncStatus {
  Idle = 'Idle',
  Syncing = 'Syncing',
  Offline = 'Offline',
  Failed = 'Failed',
  ContentRejected = 'ContentRejected',
  Conflict = 'Conflict',
  ReauthenticationRequired = 'ReauthenticationRequired'
}

/** 按名称转换原生 ProfileSyncStatus，未知名称会抛出异常。 */
export function parseProfileSyncStatus(value: Shared.ProfileSyncStatus): ProfileSyncStatus;
/** null 和 undefined 均返回 null，默认展示值由调用方决定。 */
export function parseProfileSyncStatus(value: Shared.ProfileSyncStatus | null | undefined): ProfileSyncStatus | null;
export function parseProfileSyncStatus(value: Shared.ProfileSyncStatus | null | undefined): ProfileSyncStatus | null {
  return value == null ? null : readEnumName(ProfileSyncStatus, value.name, 'ProfileSyncStatus');
}

/** 共享层 ProfileError 的原生枚举名。 */
export enum ProfileError {
  StatsReadFailed = 'StatsReadFailed',
  NicknameTooLong = 'NicknameTooLong',
  NicknameSaveFailed = 'NicknameSaveFailed',
  AvatarUploadFailed = 'AvatarUploadFailed',
  SyncUnavailable = 'SyncUnavailable'
}

/** 按名称转换原生 ProfileError，未知名称会抛出异常。 */
export function parseProfileError(value: Shared.ProfileError): ProfileError;
/** null 和 undefined 均返回 null，默认展示值由调用方决定。 */
export function parseProfileError(value: Shared.ProfileError | null | undefined): ProfileError | null;
export function parseProfileError(value: Shared.ProfileError | null | undefined): ProfileError | null {
  return value == null ? null : readEnumName(ProfileError, value.name, 'ProfileError');
}

/** 共享层 AuthMode 的原生枚举名。 */
export enum AuthMode {
  Login = 'Login',
  Register = 'Register'
}

/** 按名称转换原生 AuthMode，未知名称会抛出异常。 */
export function parseAuthMode(value: Shared.AuthMode): AuthMode;
/** null 和 undefined 均返回 null，默认展示值由调用方决定。 */
export function parseAuthMode(value: Shared.AuthMode | null | undefined): AuthMode | null;
export function parseAuthMode(value: Shared.AuthMode | null | undefined): AuthMode | null {
  return value == null ? null : readEnumName(AuthMode, value.name, 'AuthMode');
}

/** 共享层 AuthFailureReason 的原生枚举名。 */
export enum AuthFailureReason {
  InvalidEmail = 'InvalidEmail',
  InvalidCredentials = 'InvalidCredentials',
  EmailAlreadyRegistered = 'EmailAlreadyRegistered',
  InvalidVerificationCode = 'InvalidVerificationCode',
  VerificationExpired = 'VerificationExpired',
  WeakPassword = 'WeakPassword',
  RateLimited = 'RateLimited',
  AccountRejected = 'AccountRejected',
  StorageError = 'StorageError',
  ServiceUnavailable = 'ServiceUnavailable'
}

/** 按名称转换原生 AuthFailureReason，未知名称会抛出异常。 */
export function parseAuthFailureReason(value: Shared.AuthFailureReason): AuthFailureReason;
/** null 和 undefined 均返回 null，默认展示值由调用方决定。 */
export function parseAuthFailureReason(value: Shared.AuthFailureReason | null | undefined): AuthFailureReason | null;
export function parseAuthFailureReason(value: Shared.AuthFailureReason | null | undefined): AuthFailureReason | null {
  return value == null ? null : readEnumName(AuthFailureReason, value.name, 'AuthFailureReason');
}

/** 共享层 TimelineError 的原生枚举名。 */
export enum TimelineError {
  ReadFailed = 'ReadFailed',
  WriteFailed = 'WriteFailed',
  MissingNote = 'MissingNote'
}

/** 按名称转换原生 TimelineError，未知名称会抛出异常。 */
export function parseTimelineError(value: Shared.TimelineError): TimelineError;
/** null 和 undefined 均返回 null，默认展示值由调用方决定。 */
export function parseTimelineError(value: Shared.TimelineError | null | undefined): TimelineError | null;
export function parseTimelineError(value: Shared.TimelineError | null | undefined): TimelineError | null {
  return value == null ? null : readEnumName(TimelineError, value.name, 'TimelineError');
}

/** 共享层 SaveStatus 的原生枚举名。 */
export enum SaveStatus {
  Pending = 'Pending',
  Saving = 'Saving',
  Saved = 'Saved',
  Failed = 'Failed'
}

/** 按名称转换原生 SaveStatus，未知名称会抛出异常。 */
export function parseSaveStatus(value: Shared.SaveStatus): SaveStatus;
/** null 和 undefined 均返回 null，默认展示值由调用方决定。 */
export function parseSaveStatus(value: Shared.SaveStatus | null | undefined): SaveStatus | null;
export function parseSaveStatus(value: Shared.SaveStatus | null | undefined): SaveStatus | null {
  return value == null ? null : readEnumName(SaveStatus, value.name, 'SaveStatus');
}

/** 共享层 ScrollMode 的原生枚举名。 */
export enum ScrollMode {
  Tail = 'Tail',
  Locate = 'Locate'
}

/** 按名称转换原生 ScrollMode，未知名称会抛出异常。 */
export function parseScrollMode(value: Shared.ScrollMode): ScrollMode;
/** null 和 undefined 均返回 null，默认展示值由调用方决定。 */
export function parseScrollMode(value: Shared.ScrollMode | null | undefined): ScrollMode | null;
export function parseScrollMode(value: Shared.ScrollMode | null | undefined): ScrollMode | null {
  return value == null ? null : readEnumName(ScrollMode, value.name, 'ScrollMode');
}

// 原生枚举的 name 只声明为 string，仅接受共享声明中存在的成员。
function readEnumName<T extends string>(members: Readonly<Record<string, T>>, name: string, enumName: string): T {
  if (!Object.prototype.hasOwnProperty.call(members, name)) {
    throw new Error(`未知的${enumName}：${name}`);
  }
  return members[name];
}
