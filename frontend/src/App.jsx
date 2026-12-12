import { useState, useEffect } from "react";
import { TransformWrapper, TransformComponent } from "react-zoom-pan-pinch";
import "./App.css";

const API = "http://localhost:8080/api";

export default function App() {
  const [drawings, setDrawings] = useState([]);
  const [selectedId, setSelectedId] = useState(null);
  const [details, setDetails] = useState(null);

  // Upload & polling state
  const [jobStatus, setJobStatus] = useState("");
  const [uploading, setUploading] = useState(false);

  // Overlay toggles & selection
  const [showBom, setShowBom] = useState(true);
  const [showCallouts, setShowCallouts] = useState(true);
  const [showDiff, setShowDiff] = useState(true);
  const [highlightedId, setHighlightedId] = useState(null);

  // Inline BOM editing
  const [editingItemId, setEditingItemId] = useState(null);
  const [editForm, setEditForm] = useState({ partName: "", quantity: 1, materialSpec: "" });

  // Diff state
  const [revAId, setRevAId] = useState("");
  const [revBId, setRevBId] = useState("");
  const [diffResult, setDiffResult] = useState(null);
  const [diffLoading, setDiffLoading] = useState(false);

  // Right panel tab
  const [activeTab, setActiveTab] = useState("bom");

  const fetchDrawings = async () => {
    const res = await fetch(`${API}/drawings`);
    const data = await res.json();
    setDrawings(data);
    if (data.length > 0 && !selectedId) {
      setSelectedId(data[0].id);
    }
  };

  const fetchDetails = async (id) => {
    if (!id) return;
    const res = await fetch(`${API}/drawings/${id}`);
    const data = await res.json();
    setDetails(data);
  };

  useEffect(() => {
    fetchDrawings();
  }, []);

  useEffect(() => {
    if (selectedId) fetchDetails(selectedId);
  }, [selectedId]);

  const handleUpload = async (e) => {
    const file = e.target.files[0];
    if (!file) return;

    setUploading(true);
    setJobStatus("Uploading...");
    const formData = new FormData();
    formData.append("file", file);

    try {
      const res = await fetch(`${API}/drawings/upload`, { method: "POST", body: formData });
      const job = await res.json();
      setJobStatus(`Job queued (${job.status})...`);

      const poll = setInterval(async () => {
        const jRes = await fetch(`${API}/jobs/${job.id}`);
        const jData = await jRes.json();
        setJobStatus(`Extraction: ${jData.status}`);

        if (jData.status === "COMPLETED" || jData.status === "FAILED") {
          clearInterval(poll);
          setUploading(false);
          if (jData.status === "COMPLETED") {
            setJobStatus("Extraction complete!");
            await fetchDrawings();
            setSelectedId(jData.drawingId);
            await fetchDetails(jData.drawingId);
          } else {
            setJobStatus(`Failed: ${jData.errorMessage}`);
          }
        }
      }, 2000);
    } catch (err) {
      setUploading(false);
      setJobStatus(`Error: ${err.message}`);
    }
  };

  const startEdit = (item) => {
    setEditingItemId(item.id);
    setEditForm({
      partName: item.partName || "",
      quantity: item.quantity || 1,
      materialSpec: item.materialSpec || "",
    });
  };

  const saveEdit = async (itemId) => {
    await fetch(`${API}/bom/${itemId}`, {
      method: "PATCH",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        partName: editForm.partName,
        quantity: Number(editForm.quantity),
        materialSpec: editForm.materialSpec,
        editedBy: "engineer_1",
      }),
    });
    setEditingItemId(null);
    fetchDetails(selectedId);
  };

  const runDiff = async () => {
    if (!revAId || !revBId) return;
    setDiffLoading(true);
    try {
      const res = await fetch(`${API}/diff`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          revADrawingId: Number(revAId),
          revBDrawingId: Number(revBId),
        }),
      });
      const data = await res.json();
      setDiffResult(data);
      setSelectedId(Number(revBId));
      setActiveTab("diff");
    } finally {
      setDiffLoading(false);
    }
  };

  const boxStyle = (x, y, w, h, color, isHighlighted) => ({
    position: "absolute",
    left: `${(x || 0) / 10}%`,
    top: `${(y || 0) / 10}%`,
    width: `${(w || 0) / 10}%`,
    height: `${(h || 0) / 10}%`,
    border: `${isHighlighted ? 3 : 2}px solid ${color}`,
    backgroundColor: isHighlighted ? `${color}44` : `${color}22`,
    boxSizing: "border-box",
    cursor: "pointer",
  });

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="brand">Drawing Analyzer &amp; Diff Engine</div>

        <div className="controls">
          <label className="upload-btn">
            {uploading ? "Processing..." : "+ Upload Drawing"}
            <input type="file" accept="image/png,image/jpeg" onChange={handleUpload} hidden disabled={uploading} />
          </label>
          {jobStatus && <span className="status-pill">{jobStatus}</span>}

          <select
            value={selectedId || ""}
            onChange={(e) => setSelectedId(Number(e.target.value))}
          >
            <option value="">Select Drawing</option>
            {drawings.map((d) => (
              <option key={d.id} value={d.id}>
                #{d.id} {d.fileName} ({d.revisionCode || "No Rev"})
              </option>
            ))}
          </select>
        </div>

        <div className="diff-controls">
          <select value={revAId} onChange={(e) => setRevAId(e.target.value)}>
            <option value="">Rev A</option>
            {drawings.map((d) => (
              <option key={d.id} value={d.id}>#{d.id} {d.fileName}</option>
            ))}
          </select>
          <span>vs</span>
          <select value={revBId} onChange={(e) => setRevBId(e.target.value)}>
            <option value="">Rev B</option>
            {drawings.map((d) => (
              <option key={d.id} value={d.id}>#{d.id} {d.fileName}</option>
            ))}
          </select>
          <button onClick={runDiff} disabled={!revAId || !revBId || diffLoading}>
            {diffLoading ? "Comparing..." : "Compare"}
          </button>
        </div>
      </header>

      <main className="workspace">
        {/* LEFT: Pan & Zoom Interactive Canvas */}
        <section className="canvas-pane">
          <div className="canvas-toolbar">
            <label><input type="checkbox" checked={showBom} onChange={(e) => setShowBom(e.target.checked)} /> BOM Boxes (Blue)</label>
            <label><input type="checkbox" checked={showCallouts} onChange={(e) => setShowCallouts(e.target.checked)} /> Callouts (Amber)</label>
            <label><input type="checkbox" checked={showDiff} onChange={(e) => setShowDiff(e.target.checked)} /> Diff Regions (Red)</label>
          </div>

          {selectedId ? (
            <TransformWrapper initialScale={1} minScale={0.5} maxScale={6}>
              {({ zoomIn, zoomOut, resetTransform }) => (
                <>
                  <div className="zoom-buttons">
                    <button onClick={() => zoomIn()}>+</button>
                    <button onClick={() => zoomOut()}>-</button>
                    <button onClick={() => resetTransform()}>Reset</button>
                  </div>
                  <TransformComponent wrapperStyle={{ width: "100%", height: "100%" }}>
                    <div className="image-stage">
                      <img
                        src={`${API}/drawings/${selectedId}/image`}
                        alt="Engineering Drawing"
                        className="blueprint-img"
                      />

                      {showBom &&
                        details?.bomItems?.map((item) => (
                          <div
                            key={`bom-${item.id}`}
                            title={`BOM #${item.itemNumber}: ${item.partName} (Qty: ${item.quantity})`}
                            style={boxStyle(item.bboxX, item.bboxY, item.bboxW, item.bboxH, "#3b82f6", highlightedId === `bom-${item.id}`)}
                            onClick={() => {
                              setHighlightedId(`bom-${item.id}`);
                              setActiveTab("bom");
                            }}
                          />
                        ))}

                      {showCallouts &&
                        details?.callouts?.map((c) => (
                          <div
                            key={`callout-${c.id}`}
                            title={`${c.calloutType}: ${c.textValue}`}
                            style={boxStyle(c.bboxX, c.bboxY, c.bboxW, c.bboxH, "#f59e0b", highlightedId === `callout-${c.id}`)}
                            onClick={() => {
                              setHighlightedId(`callout-${c.id}`);
                              setActiveTab("callouts");
                            }}
                          />
                        ))}

                      {showDiff &&
                        diffResult?.visualChanges?.map((vc, idx) => (
                          <div
                            key={`diff-${idx}`}
                            title={`${vc.changeType}: ${vc.description}`}
                            style={boxStyle(vc.bbox[0], vc.bbox[1], vc.bbox[2], vc.bbox[3], "#ef4444", false)}
                          />
                        ))}
                    </div>
                  </TransformComponent>
                </>
              )}
            </TransformWrapper>
          ) : (
            <div className="empty-state">Upload a 2D blueprint PNG/JPG to begin extraction.</div>
          )}
        </section>

        {/* RIGHT: Metadata, BOM, Callouts, Diff, Audit */}
        <aside className="inspector-pane">
          <div className="tabs">
            <button className={activeTab === "bom" ? "active" : ""} onClick={() => setActiveTab("bom")}>Title &amp; BOM</button>
            <button className={activeTab === "callouts" ? "active" : ""} onClick={() => setActiveTab("callouts")}>Callouts</button>
            <button className={activeTab === "diff" ? "active" : ""} onClick={() => setActiveTab("diff")}>Diff</button>
            <button className={activeTab === "audit" ? "active" : ""} onClick={() => setActiveTab("audit")}>Audit ({details?.auditLogs?.length || 0})</button>
          </div>

          <div className="tab-body">
            {activeTab === "bom" && details && (
              <>
                <h3>Title Block</h3>
                <div className="meta-grid">
                  <div><strong>Part #:</strong> {details.drawing.partNumber || "—"}</div>
                  <div><strong>Rev:</strong> {details.drawing.revisionCode || "—"}</div>
                  <div><strong>Material:</strong> {details.drawing.material || "—"}</div>
                  <div><strong>Scale:</strong> {details.drawing.scale || "—"}</div>
                  <div><strong>Units:</strong> {details.drawing.units || "—"}</div>
                  <div><strong>Author/Date:</strong> {details.drawing.authorDate || "—"}</div>
                </div>

                <h3>Bill of Materials (Editable)</h3>
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>#</th>
                      <th>Part Name</th>
                      <th>Qty</th>
                      <th>Material</th>
                      <th>Action</th>
                    </tr>
                  </thead>
                  <tbody>
                    {details.bomItems.map((item) => (
                      <tr
                        key={item.id}
                        className={highlightedId === `bom-${item.id}` ? "row-highlight" : ""}
                        onClick={() => setHighlightedId(`bom-${item.id}`)}
                      >
                        <td>{item.itemNumber}</td>
                        <td>
                          {editingItemId === item.id ? (
                            <input
                              value={editForm.partName}
                              onChange={(e) => setEditForm({ ...editForm, partName: e.target.value })}
                            />
                          ) : (
                            item.partName
                          )}
                        </td>
                        <td>
                          {editingItemId === item.id ? (
                            <input
                              type="number"
                              style={{ width: "55px" }}
                              value={editForm.quantity}
                              onChange={(e) => setEditForm({ ...editForm, quantity: e.target.value })}
                            />
                          ) : (
                            item.quantity
                          )}
                        </td>
                        <td>
                          {editingItemId === item.id ? (
                            <input
                              value={editForm.materialSpec}
                              onChange={(e) => setEditForm({ ...editForm, materialSpec: e.target.value })}
                            />
                          ) : (
                            item.materialSpec
                          )}
                        </td>
                        <td>
                          {editingItemId === item.id ? (
                            <button onClick={() => saveEdit(item.id)}>Save</button>
                          ) : (
                            <button onClick={() => startEdit(item)}>Edit</button>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </>
            )}

            {activeTab === "callouts" && details && (
              <>
                <h3>Extracted Callouts &amp; Tolerances</h3>
                <ul className="list-cards">
                  {details.callouts.map((c) => (
                    <li
                      key={c.id}
                      className={highlightedId === `callout-${c.id}` ? "row-highlight" : ""}
                      onClick={() => setHighlightedId(`callout-${c.id}`)}
                    >
                      <span className="badge">{c.calloutType}</span> {c.textValue}
                    </li>
                  ))}
                </ul>
              </>
            )}

            {activeTab === "diff" && (
              <>
                <h3>BOM Changes</h3>
                {!diffResult ? (
                  <p>Select Rev A and Rev B in the top bar and click Compare.</p>
                ) : (
                  <>
                    <ul className="list-cards">
                      {diffResult.bomChanges.length === 0 && <li>No BOM differences detected.</li>}
                      {diffResult.bomChanges.map((bc, i) => (
                        <li key={i}>
                          <span className={`badge badge-${bc.changeType.toLowerCase()}`}>{bc.changeType}</span>{" "}
                          Item #{bc.itemNumber} ({bc.field}): {bc.oldValue || "—"} → {bc.newValue || "—"}
                        </li>
                      ))}
                    </ul>

                    <h3>Visual / Geometric Changes</h3>
                    <ul className="list-cards">
                      {diffResult.visualChanges.length === 0 && <li>No visual changes detected.</li>}
                      {diffResult.visualChanges.map((vc, i) => (
                        <li key={i}>
                          <span className={`badge badge-${vc.changeType.toLowerCase()}`}>{vc.changeType}</span>{" "}
                          {vc.description}
                        </li>
                      ))}
                    </ul>
                  </>
                )}
              </>
            )}

            {activeTab === "audit" && details && (
              <>
                <h3>Override Audit Trail</h3>
                <ul className="list-cards">
                  {details.auditLogs.length === 0 && <li>No manual overrides recorded yet.</li>}
                  {details.auditLogs.map((log) => (
                    <li key={log.id}>
                      <strong>{log.fieldName}</strong>: {log.oldValue} → <strong>{log.newValue}</strong>
                      <div className="subtext">by {log.editedBy} at {new Date(log.editedAt).toLocaleString()}</div>
                    </li>
                  ))}
                </ul>
              </>
            )}
          </div>
        </aside>
      </main>
    </div>
  );
}