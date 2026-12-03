import { cn } from '@/shared/lib/utils';
import {
  type ContractStatus,
  type ItemStatus,
  CONTRACT_STATUS_INFO,
  ITEM_STATUS_INFO,
} from '@/entities/user/user.types';

type StatusType = 'contract' | 'item';

/**
 * Map tĩnh từ class màu chữ sang class màu nền cho chấm trạng thái.
 * Không dùng string.replace('text-', 'bg-') vì Tailwind v4 chỉ sinh class
 * xuất hiện nguyên văn trong source — class tạo động sẽ bị purge.
 */
const DOT_BG_BY_TEXT: Record<string, string> = {
  'text-gray-600': 'bg-gray-400',
  'text-gray-700': 'bg-gray-400',
  'text-slate-600': 'bg-slate-400',
  'text-blue-600': 'bg-blue-500',
  'text-blue-700': 'bg-blue-500',
  'text-amber-600': 'bg-amber-500',
  'text-amber-700': 'bg-amber-500',
  'text-amber-800': 'bg-amber-500',
  'text-emerald-700': 'bg-emerald-500',
  'text-emerald-800': 'bg-emerald-500',
  'text-red-700': 'bg-red-500',
  'text-rose-800': 'bg-rose-500',
  'text-violet-600': 'bg-violet-500',
};

const dotBgClass = (textColor: string) => DOT_BG_BY_TEXT[textColor] ?? 'bg-gray-400';

interface StatusBadgeProps {
  type: StatusType;
  status: ContractStatus | ItemStatus;
  size?: 'sm' | 'md' | 'lg';
  className?: string;
}

export function StatusBadge({ type, status, size = 'md', className }: StatusBadgeProps) {
  const info = type === 'contract'
    ? CONTRACT_STATUS_INFO[status as ContractStatus]
    : ITEM_STATUS_INFO[status as ItemStatus];

  const sizeClasses = {
    sm: 'text-xs px-2 py-0.5',
    md: 'text-xs px-2.5 py-1',
    lg: 'text-sm px-3 py-1.5',
  };

  if (!info) {
    const rawStatus = String(status || '').toUpperCase();
    const isPending = rawStatus.includes('PENDING') || rawStatus.includes('CHO');
    const isSuccess = rawStatus.includes('APPROVED') || rawStatus.includes('ACTIVE') || rawStatus.includes('COMPLETED') || rawStatus.includes('AVAILABLE');
    const isDanger = rawStatus.includes('REJECTED') || rawStatus.includes('CANCEL') || rawStatus.includes('DAMAGED') || rawStatus.includes('OVERDUE');

    const fallbackBg = isPending ? 'bg-amber-100' : isSuccess ? 'bg-emerald-100' : isDanger ? 'bg-rose-100' : 'bg-gray-100';
    const fallbackColor = isPending ? 'text-amber-800' : isSuccess ? 'text-emerald-800' : isDanger ? 'text-rose-800' : 'text-gray-700';

    return (
      <span
        className={cn(
          'inline-flex items-center gap-1.5 rounded-full font-medium transition-all duration-200',
          fallbackBg,
          fallbackColor,
          sizeClasses[size],
          className
        )}
      >
        <span className={cn('inline-block rounded-full', size === 'sm' ? 'h-1.5 w-1.5' : 'h-2 w-2', dotBgClass(fallbackColor))} />
        {String(status || '')}
      </span>
    );
  }

  return (
    <span
      className={cn(
        'inline-flex items-center gap-1.5 rounded-full font-medium transition-all duration-200',
        info.bgColor,
        info.color,
        sizeClasses[size],
        className
      )}
    >
      <span className={cn(
        'inline-block rounded-full',
        size === 'sm' ? 'h-1.5 w-1.5' : 'h-2 w-2',
        dotBgClass(info.color)
      )} />
      {info.label}
    </span>
  );
}
