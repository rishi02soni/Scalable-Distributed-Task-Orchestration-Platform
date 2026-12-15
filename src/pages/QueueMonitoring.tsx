import React from 'react';
import {
  Database,
  RefreshCw,
} from 'lucide-react';
import { Card, CardHeader, CardTitle, CardDescription, CardContent } from '../components/ui/Card';
import { Button } from '../components/ui/Button';
import { useQueueStats } from '../hooks/useQueue';

export const QueueMonitoring: React.FC = () => {
  const { data: queue, isLoading, refetch } = useQueueStats();

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-xl font-bold tracking-tight text-white">Queue Telemetry & Apache Kafka</h1>
          <p className="text-xs text-slate-400 mt-0.5">
            Real-time inspection of job states and scheduled retries
          </p>
        </div>
        <Button variant="secondary" size="sm" onClick={() => refetch()}>
          <RefreshCw className="w-3.5 h-3.5 mr-1" />
          <span>Refresh Telemetry</span>
        </Button>
      </div>

      {/* Main KPI Row */}
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
        <Card className="p-4 border-blue-900/40 bg-blue-950/20">
          <span className="text-xs text-slate-400">Queued jobs</span>
          <span className="text-2xl font-bold font-mono text-blue-400 block mt-1">
            {queue?.queueDepth ?? 0}
          </span>
          <span className="text-[11px] text-slate-500 font-mono mt-0.5 block truncate">
            {queue?.streamName || 'jobs.ready'}
          </span>
        </Card>

        <Card className="p-4 border-amber-900/40 bg-amber-950/20">
          <span className="text-xs text-slate-400">Running jobs</span>
          <span className="text-2xl font-bold font-mono text-amber-400 block mt-1">
            {queue?.pendingMessages ?? 0}
          </span>
          <span className="text-[11px] text-slate-500 font-mono mt-0.5 block">
            Executing on workers
          </span>
        </Card>

        <Card className="p-4 border-rose-900/40 bg-rose-950/20">
          <span className="text-xs text-slate-400">Failed jobs</span>
          <span className="text-2xl font-bold font-mono text-rose-400 block mt-1">
            {queue?.dlqSize ?? 0}
          </span>
          <span className="text-[11px] text-slate-500 font-mono mt-0.5 block">
            Retries exhausted
          </span>
        </Card>

        <Card className="p-4 border-emerald-900/40 bg-emerald-950/20">
          <span className="text-xs text-slate-400">Delayed / Retrying</span>
          <span className="text-2xl font-bold font-mono text-emerald-400 block mt-1">
            {queue?.delayedQueueSize ?? 0}
          </span>
          <span className="text-[11px] text-slate-500 font-mono mt-0.5 block">
            ZSET Backoff timers
          </span>
        </Card>
      </div>

      <div>
        <Card>
          <CardHeader>
            <CardTitle className="text-sm flex items-center gap-2">
              <Database className="w-4 h-4 text-emerald-400" />
              <span>Queue Performance & Architecture</span>
            </CardTitle>
            <CardDescription>Throughput metrics and topic details</CardDescription>
          </CardHeader>
          <CardContent className="space-y-4 text-xs font-mono">
            <div className="p-3 bg-slate-900/80 rounded-lg border border-slate-800 space-y-2">
              <div className="flex justify-between">
                <span className="text-slate-400">Completed last minute:</span>
                <span className="text-emerald-400 font-semibold">{queue?.throughputPerMinute ?? 0} jobs/min</span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-400">Estimated drain time:</span>
                <span className="text-blue-400 font-semibold">
                  {((queue?.estimatedLatencySeconds ?? 0) * 1000).toFixed(0)} ms
                </span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-400">Topic:</span>
                <span className="text-slate-200">{queue?.streamName || 'jobs.ready'}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-400">Dead Letter Queue:</span>
                <span className="text-rose-400">jobs.dlq</span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-400">Delayed Retry ZSet:</span>
                <span className="text-amber-400">job:delayed</span>
              </div>
            </div>

            <div className="p-3 bg-blue-950/30 border border-blue-900/40 rounded-lg text-slate-300 space-y-1 font-sans text-xs">
              <span className="font-semibold text-blue-400 block font-mono">Delivery Guarantees</span>
              <p className="text-slate-400 leading-relaxed text-[11px]">
                Kafka delivers jobs at least once. Workers claim queued jobs using MongoDB version checks. The recovery scheduler requeues orphaned work.
              </p>
            </div>
          </CardContent>
        </Card>
      </div>

    </div>
  );
};
