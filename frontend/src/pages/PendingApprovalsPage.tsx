import { useCallback, useEffect, useState } from 'react';
import { api } from '../api/client';
import ChangeDiffTable from '../components/ChangeDiffTable';
import type { ChangeRequest, RuleChange } from '../types';

type Decision = 'approve' | 'reject';

function normalizeChanges(raw: ChangeRequest['changes']): RuleChange[] {
  if (!raw || !Array.isArray(raw)) return [];
  return raw.map((c) => ({
    field: String(c.field ?? ''),
    label: String(c.label ?? c.field ?? '变更'),
    oldValue: typeof c.oldValue === 'string' ? c.oldValue : JSON.stringify(c.oldValue ?? '', null, 2),
    newValue: typeof c.newValue === 'string' ? c.newValue : JSON.stringify(c.newValue ?? '', null, 2),
  }));
}

export default function PendingApprovalsPage() {
  const [items, setItems] = useState<ChangeRequest[]>([]);
  const [message, setMessage] = useState('');
  const [expandedId, setExpandedId] = useState<string | null>(null);
  const [dialog, setDialog] = useState<{ id: string; title: string; decision: Decision } | null>(
    null,
  );
  const [dialogComment, setDialogComment] = useState('');
  const [dialogError, setDialogError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const load = useCallback(async () => {
    try {
      setItems(await api.listPendingChangeRequests());
    } catch (err) {
      setMessage(err instanceof Error ? err.message : '加载失败');
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const openDialog = (cr: ChangeRequest, decision: Decision) => {
    setDialog({
      id: cr.id,
      title: cr.title ?? cr.requestType,
      decision,
    });
    setDialogComment(decision === 'approve' ? '同意' : '');
    setDialogError('');
  };

  const closeDialog = () => {
    if (submitting) return;
    setDialog(null);
    setDialogComment('');
    setDialogError('');
  };

  const confirmDecision = async () => {
    if (!dialog) return;
    const comment = dialogComment.trim();
    if (!comment) {
      setDialogError('请填写审批意见');
      return;
    }
    setSubmitting(true);
    setDialogError('');
    try {
      if (dialog.decision === 'approve') {
        await api.approveChangeRequest(dialog.id, comment);
        setMessage('已批准并生效');
      } else {
        await api.rejectChangeRequest(dialog.id, comment);
        setMessage('已驳回');
      }
      setDialog(null);
      setDialogComment('');
      setExpandedId(null);
      await load();
    } catch (err) {
      setDialogError(err instanceof Error ? err.message : '操作失败');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="pending-page">
      <div className="page-header">
        <h2>待审批</h2>
      </div>
      <p className="muted">
        Checker 登录后处理 Maker 提交的规则变更（SoD：不能批自己的单）。绿色「✓」批准，红色「✕」驳回；点击后填写意见确认。
      </p>
      {message && <div className="info-banner">{message}</div>}

      <div className="approval-list" style={{ marginTop: 12 }}>
        {items.length === 0 && <div className="panel muted">暂无待审批项</div>}
        {items.map((cr) => {
          const changes = normalizeChanges(cr.changes);
          const open = expandedId === cr.id;
          return (
            <article key={cr.id} className={`panel approval-card ${open ? 'expanded' : ''}`}>
              <header className="approval-card-head">
                <div>
                  <strong>{cr.title ?? cr.requestType}</strong>
                  <div className="approval-meta muted">
                    <code>{cr.id}</code>
                    <span>目标 {cr.targetId}</span>
                    <span>Maker {cr.maker?.username ?? '—'}</span>
                    <span>{cr.status}</span>
                    <span>{changes.length} 项变更</span>
                  </div>
                </div>
                <div className="approval-ops">
                  <button
                    type="button"
                    className="btn-secondary btn-small"
                    onClick={() => setExpandedId(open ? null : cr.id)}
                  >
                    {open ? '收起对比' : '查看修改'}
                  </button>
                  <button
                    type="button"
                    className="icon-btn icon-btn-approve"
                    title="批准"
                    aria-label="批准"
                    onClick={() => openDialog(cr, 'approve')}
                  >
                    ✓
                  </button>
                  <button
                    type="button"
                    className="icon-btn icon-btn-reject"
                    title="驳回"
                    aria-label="驳回"
                    onClick={() => openDialog(cr, 'reject')}
                  >
                    ✕
                  </button>
                </div>
              </header>
              {open && (
                <div className="approval-diff">
                  <h4>变更对比</h4>
                  <ChangeDiffTable changes={changes} />
                </div>
              )}
            </article>
          );
        })}
      </div>

      {dialog && (
        <div className="modal-backdrop" role="presentation" onClick={closeDialog}>
          <div
            className="modal-dialog"
            role="dialog"
            aria-modal="true"
            aria-labelledby="approval-dialog-title"
            onClick={(e) => e.stopPropagation()}
          >
            <h3 id="approval-dialog-title">
              {dialog.decision === 'approve' ? '确认批准' : '确认驳回'}
            </h3>
            <p className="muted">
              变更单：<strong>{dialog.title}</strong>（{dialog.id}）
            </p>
            <label>
              审批意见
              <textarea
                rows={4}
                value={dialogComment}
                onChange={(e) => setDialogComment(e.target.value)}
                placeholder={
                  dialog.decision === 'approve' ? '请填写批准意见' : '请填写驳回原因（必填）'
                }
                autoFocus
              />
            </label>
            {dialogError && <div className="error-banner">{dialogError}</div>}
            <div className="modal-actions">
              <button type="button" className="btn-secondary" onClick={closeDialog} disabled={submitting}>
                取消
              </button>
              <button
                type="button"
                className={dialog.decision === 'approve' ? 'btn-approve' : 'btn-danger'}
                onClick={() => void confirmDecision()}
                disabled={submitting || !dialogComment.trim()}
              >
                {submitting
                  ? '提交中…'
                  : dialog.decision === 'approve'
                    ? '确认批准'
                    : '确认驳回'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
