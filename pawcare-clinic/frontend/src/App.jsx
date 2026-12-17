import { useEffect, useState } from "react";

const INITIAL_FORM = {
  petName: "",
  ownerName: "",
  kennelType: "SMALL",
  checkInDate: "2026-12-24",
  nights: 2,
};

function formatVnd(amount) {
  if (amount == null) return "-";
  return `${Number(amount).toLocaleString("vi-VN")} VND`;
}

async function apiRequest(url, options = {}) {
  const res = await fetch(url, options);
  const text = await res.text();
  let data = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = null;
  }
  if (!res.ok) {
    throw new Error(data?.error || `Lỗi máy chủ (HTTP ${res.status})`);
  }
  return data;
}

export default function App() {
  const [today, setToday] = useState("...");
  const [stays, setStays] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [statusFilter, setStatusFilter] = useState("");
  const [petNameFilter, setPetNameFilter] = useState("");
  const [reportDate, setReportDate] = useState("2026-12-26");
  const [report, setReport] = useState(null);
  const [rescheduleDates, setRescheduleDates] = useState({});
  const [loyaltyCodes, setLoyaltyCodes] = useState({});
  const [historyPanel, setHistoryPanel] = useState(null);
  const [banner, setBanner] = useState(null);
  const [busy, setBusy] = useState(false);

  async function loadStays(petName = petNameFilter, status = statusFilter) {
    const params = new URLSearchParams();
    if (petName.trim()) params.set("petName", petName);
    if (status.trim()) params.set("status", status);
    const query = params.toString();
    const data = await apiRequest(`/api/stays${query ? `?${query}` : ""}`);
    setStays(data);
  }

  async function loadReport(dateValue = reportDate) {
    const params = new URLSearchParams({ date: dateValue });
    const data = await apiRequest(`/api/reports/daily?${params.toString()}`);
    setReport(data);
  }

  useEffect(() => {
    apiRequest("/api/health")
      .then((data) => setToday(data.today || "2026-12-20"))
      .catch(() => setBanner({ type: "err", text: "Chưa kết nối được Backend tại cổng 8080." }));

    loadStays("", "").catch((err) => setBanner({ type: "err", text: err.message }));
    loadReport("2026-12-26").catch(() => {});
  }, []);

  async function runAction(fn) {
    setBusy(true);
    try {
      await fn();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setBusy(false);
    }
  }

  async function handleCreateStay(e) {
    e.preventDefault();
    await runAction(async () => {
      const created = await apiRequest("/api/stays", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          ...form,
          nights: Number(form.nights),
        }),
      });
      setForm(INITIAL_FORM);
      setBanner({
        type: "ok",
        text: `Đã tạo đơn #${created.id} (${created.petName}) - ${formatVnd(created.totalPrice)}.`,
      });
      await loadStays();
      if (reportDate) await loadReport(reportDate).catch(() => {});
    });
  }

  async function handleFilter() {
    await runAction(async () => {
      await loadStays(petNameFilter, statusFilter);
      setBanner(null);
    });
  }

  async function handleCancel(stay) {
    await runAction(async () => {
      await apiRequest(`/api/stays/${stay.id}/cancel`, { method: "POST" });
      setBanner({ type: "ok", text: `Đã huỷ đơn #${stay.id} (${stay.petName}).` });
      await loadStays();
      if (reportDate) await loadReport(reportDate).catch(() => {});
    });
  }

  async function handleReschedule(stay) {
    const newDate = rescheduleDates[stay.id] || "";
    await runAction(async () => {
      const result = await apiRequest(`/api/stays/${stay.id}/reschedule`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ newDate }),
      });
      setBanner({
        type: "ok",
        text: `Đã đổi ngày đơn #${stay.id} sang ${result.stay.checkInDate}. Phí đổi: ${formatVnd(result.fee)}.`,
      });
      setHistoryPanel({ stayId: stay.id, history: result.history });
      await loadStays();
      if (reportDate) await loadReport(reportDate).catch(() => {});
    });
  }

  async function handleComplete(stay) {
    const loyaltyCode = loyaltyCodes[stay.id] || "";
    await runAction(async () => {
      const completed = await apiRequest(`/api/stays/${stay.id}/complete`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ loyaltyCode }),
      });
      setBanner({
        type: "ok",
        text: `Đã hoàn tất đơn #${stay.id}. Giảm giá: ${formatVnd(completed.discount)}, Thực thu: ${formatVnd(completed.finalAmount)}.`,
      });
      await loadStays();
      if (reportDate) await loadReport(reportDate).catch(() => {});
    });
  }

  async function handleViewHistory(stayId) {
    await runAction(async () => {
      const data = await apiRequest(`/api/stays/${stayId}/reschedules`);
      setHistoryPanel(data);
    });
  }

  async function handleLoadReport() {
    await runAction(async () => {
      await loadReport(reportDate);
      setBanner(null);
    });
  }

  function effectiveFinalAmount(stay) {
    if (stay.status !== "COMPLETED") return "-";
    const amount =
      stay.finalAmount ?? stay.totalPrice + (stay.totalFee || 0) - (stay.discount || 0);
    return formatVnd(amount);
  }

  return (
    <div>
      <h1>PawCare - Quản lý lịch lưu trú thú cưng</h1>
      <div className="meta">Ngày hệ thống (TODAY): {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn lưu trú mới</h3>
        <form className="form-grid" onSubmit={handleCreateStay}>
          <input
            placeholder="Tên thú cưng"
            value={form.petName}
            onChange={(e) => setForm({ ...form, petName: e.target.value })}
            required
          />
          <input
            placeholder="Tên chủ nuôi"
            value={form.ownerName}
            onChange={(e) => setForm({ ...form, ownerName: e.target.value })}
            required
          />
          <select
            value={form.kennelType}
            onChange={(e) => setForm({ ...form, kennelType: e.target.value })}
          >
            <option value="SMALL">Chuồng SMALL (200.000/đêm)</option>
            <option value="LARGE">Chuồng LARGE (250.000/đêm)</option>
          </select>
          <input
            type="date"
            value={form.checkInDate}
            onChange={(e) => setForm({ ...form, checkInDate: e.target.value })}
            required
          />
          <input
            type="number"
            min="1"
            max="30"
            value={form.nights}
            onChange={(e) => setForm({ ...form, nights: e.target.value })}
            required
          />
          <button type="submit" disabled={busy}>
            Đặt lịch
          </button>
        </form>
      </div>

      <div className="card">
        <h3>Danh sách đơn lưu trú</h3>
        <div className="filter-row">
          <input
            placeholder="Tìm theo tên thú cưng..."
            value={petNameFilter}
            onChange={(e) => setPetNameFilter(e.target.value)}
          />
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            <option value="BOOKED">BOOKED</option>
            <option value="CANCELLED">CANCELLED</option>
            <option value="COMPLETED">COMPLETED</option>
          </select>
          <button type="button" onClick={handleFilter} disabled={busy}>
            Lọc
          </button>
        </div>

        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>ID</th>
                <th>Thú cưng</th>
                <th>Chủ nuôi</th>
                <th>Chuồng</th>
                <th>Ngày nhận</th>
                <th>Số đêm</th>
                <th>Tổng tiền</th>
                <th>Phí đổi</th>
                <th>Số lần đổi</th>
                <th>Giảm giá</th>
                <th>Thực thu</th>
                <th>Trạng thái</th>
                <th>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {stays.length === 0 ? (
                <tr>
                  <td colSpan="13">Không có đơn lưu trú phù hợp.</td>
                </tr>
              ) : (
                stays.map((stay) => (
                  <tr key={stay.id}>
                    <td>{stay.id}</td>
                    <td>{stay.petName}</td>
                    <td>{stay.ownerName}</td>
                    <td>{stay.kennelType}</td>
                    <td className="nowrap">{stay.checkInDate}</td>
                    <td>{stay.nights}</td>
                    <td className="nowrap">{formatVnd(stay.totalPrice)}</td>
                    <td className="nowrap">{formatVnd(stay.totalFee || 0)}</td>
                    <td>{stay.rescheduleCount || 0}</td>
                    <td className="nowrap">{formatVnd(stay.discount || 0)}</td>
                    <td className="nowrap">{effectiveFinalAmount(stay)}</td>
                    <td>{stay.status}</td>
                    <td>
                      <div className="actions-cell">
                        {stay.status === "BOOKED" && (
                          <>
                            <div className="action-group">
                              <input
                                type="date"
                                aria-label={`Ngày mới cho đơn ${stay.id}`}
                                value={rescheduleDates[stay.id] || ""}
                                onChange={(e) =>
                                  setRescheduleDates({
                                    ...rescheduleDates,
                                    [stay.id]: e.target.value,
                                  })
                                }
                              />
                              <button
                                type="button"
                                className="secondary"
                                disabled={busy}
                                onClick={() => handleReschedule(stay)}
                              >
                                Đổi ngày
                              </button>
                            </div>
                            <div className="action-group">
                              <input
                                placeholder="Mã (vd: PAW10)"
                                aria-label={`Mã giảm giá cho đơn ${stay.id}`}
                                value={loyaltyCodes[stay.id] || ""}
                                onChange={(e) =>
                                  setLoyaltyCodes({
                                    ...loyaltyCodes,
                                    [stay.id]: e.target.value,
                                  })
                                }
                              />
                              <button
                                type="button"
                                disabled={busy}
                                onClick={() => handleComplete(stay)}
                              >
                                Hoàn tất
                              </button>
                              <button
                                type="button"
                                className="secondary"
                                disabled={busy}
                                onClick={() => handleCancel(stay)}
                              >
                                Huỷ
                              </button>
                            </div>
                          </>
                        )}
                        <div className="action-group">
                          <button
                            type="button"
                            className="secondary"
                            disabled={busy}
                            onClick={() => handleViewHistory(stay.id)}
                          >
                            Lịch sử
                          </button>
                        </div>
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {historyPanel && (
        <div className="card">
          <div className="filter-row">
            <h3 style={{ margin: 0 }}>Lịch sử đổi ngày — Đơn #{historyPanel.stayId}</h3>
            <button
              type="button"
              className="secondary"
              onClick={() => setHistoryPanel(null)}
            >
              Đóng
            </button>
          </div>
          {historyPanel.history.length === 0 ? (
            <p>Đơn #{historyPanel.stayId} chưa có lần đổi ngày nào.</p>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Ngày cũ</th>
                  <th>Ngày mới</th>
                  <th>Số ngày báo trước</th>
                  <th>Phí đổi</th>
                  <th>Ngày thao tác</th>
                </tr>
              </thead>
              <tbody>
                {historyPanel.history.map((item) => (
                  <tr key={item.id}>
                    <td>{item.id}</td>
                    <td>{item.oldDate}</td>
                    <td>{item.newDate}</td>
                    <td>{item.daysBefore}</td>
                    <td>{formatVnd(item.fee)}</td>
                    <td>{item.rescheduledOn}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}

      <div className="card">
        <h3>Báo cáo công suất và doanh thu theo ngày</h3>
        <div className="filter-row">
          <input
            type="date"
            value={reportDate}
            onChange={(e) => setReportDate(e.target.value)}
          />
          <button type="button" onClick={handleLoadReport} disabled={busy}>
            Xem báo cáo
          </button>
        </div>

        {report && (
          <div className="report-grid">
            <div className="report-box">
              <h4>Công suất SMALL ({report.date})</h4>
              <p>
                Đang đặt: {report.capacity.SMALL.used} / {report.capacity.SMALL.max}
              </p>
              <p>Còn trống: {report.capacity.SMALL.available}</p>
            </div>
            <div className="report-box">
              <h4>Công suất LARGE ({report.date})</h4>
              <p>
                Đang đặt: {report.capacity.LARGE.used} / {report.capacity.LARGE.max}
              </p>
              <p>Còn trống: {report.capacity.LARGE.available}</p>
            </div>
            <div className="report-box">
              <h4>Doanh thu ngày {report.date}</h4>
              <p>Số đơn hoàn tất: {report.revenue.completedCount}</p>
              <p>Doanh thu gốc: {formatVnd(report.revenue.baseRevenue)}</p>
              <p>Tổng phí đổi: {formatVnd(report.revenue.totalRescheduleFee)}</p>
              <p>Tổng giảm giá: {formatVnd(report.revenue.totalDiscount)}</p>
              <p>
                <strong>Doanh thu thực thu: {formatVnd(report.revenue.netRevenue)}</strong>
              </p>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
