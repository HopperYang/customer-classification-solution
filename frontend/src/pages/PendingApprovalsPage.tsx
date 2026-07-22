import { useCallback, useEffect, useState } from 'react';
import { api } from '../api/client';
import type { ChangeRequest } from '../types';

export default function PendingApprovalsPage() {
  const [items, setItems] = useState<ChangeRequest[]>([]);
  const [message, setMessage] = useState('');
  const [comment, setComment] = useState('');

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

  const approve = async (id: string) => {
    try {
      await api.approveChangeRequest(id, comment || '同意');
      setMessage('已批准并生效');
      setComment('');
      await load();
    } catch (err) {
      setMessage(err instanceof Error ? err.message : '批准失败');
    }
  };

  const reject = async (id: string) => {
    if (!comment.trim()) {
      setMessage('驳回必须填写意见');
      return;
    }
    try {
      await api.rejectChangeRequest(id, comment);
      setMessage('已驳回');
      setComment('');
      await load();
    } catch (err) {
      setMessage(err instanceof Error ? err.message : '驳回失败');
    }
  };

  return (
    <div className="pending-page">
      <div className="page-header">
        <h2>待审批</h2>
      </div>
      <p className="muted">Checker 登录后处理 Maker 提交的规则变更（SoD：不能批自己的单）。</p>
      {message && <div className="info-banner">{message}</div>}
      <label>
        审批意见
        <input value={comment} onChange={(e) => setComment(e.target.value)} placeholder="批准可选，驳回必填" />
      </label>
      <div className="panel" style={{ marginTop: 12 }}>
        <table>
          <thead>
            <tr>
              <th>单号</th>
              <th>标题</th>
              <th>目标</th>
              <th>Maker</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            {items.map((cr) => (
              <tr key={cr.id}>
                <td>
                  <code>{cr.id}</code>
                </td>
                <td>{cr.title ?? cr.requestType}</td>
                <td>{cr.targetId}</td>
                <td>{cr.maker?.username}</td>
                <td>{cr.status}</td>
                <td className="actions">
                  <button type="button" onClick={() => void approve(cr.id)}>
                    批准
                  </button>
                  <button type="button" className="btn-secondary" onClick={() => void reject(cr.id)}>
                    驳回
                  </button>
                </td>
              </tr>
            ))}
            {items.length === 0 && (
              <tr>
                <td colSpan={6} className="muted">
                  暂无待审批项
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
