import type {SleepDayRecord} from '@/lib/sleep-app/types';

/** Keep each day's effort visible; the selected-day panel contains the full action. */
export function CalendarEffortLabel({record}:{record:SleepDayRecord}){
  return <>
    <span data-testid={'calendar-action-'+record.date} className="mt-1 line-clamp-2 w-full break-words px-0.5 text-[10px] font-normal leading-[1.35]">
      {record.actionLabel||'这晚的小记录'}
    </span>
    <span data-testid={'calendar-result-'+record.date} className="mt-0.5 text-[10px] leading-tight">
      {record.actionCompleted?'完成':'经验'}
    </span>
  </>;
}
