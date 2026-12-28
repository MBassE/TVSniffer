package main

// Minimal companion Web console (stdlib only, no external deps).
// TV app / scripts can POST session JSON to /api/sessions; browser shows them.
// This is NOT the capture engine; capture happens on the TV via VpnService.
import (
    "encoding/json"
    "log"
    "net/http"
    "sync"
    "time"
)

type Session struct {
    Protocol  string `json:"protocol"`
    Host      string `json:"host"`
    DstIP     string `json:"dstIp"`
    DstPort   int    `json:"dstPort"`
    Bytes     int    `json:"bytes"`
    Timestamp int64  `json:"timestamp"`
}

var (
    mu       sync.Mutex
    sessions []Session
)

func main() {
    http.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
        w.Header().Set("Content-Type", "text/html; charset=utf-8")
        _, _ = w.Write([]byte(`<!doctype html><title>TVSniffer</title><h1>TVSniffer sessions</h1><pre id=p>loading</pre><script>async function f(){let d=await(await fetch('/api/sessions')).json();p.textContent=JSON.stringify(d,null,2)}f();setInterval(f,2000)</script>`))
    })
    http.HandleFunc("/api/sessions", func(w http.ResponseWriter, r *http.Request) {
        w.Header().Set("Content-Type", "application/json")
        if r.Method == http.MethodPost {
            var s Session
            if err := json.NewDecoder(r.Body).Decode(&s); err != nil {
                http.Error(w, err.Error(), http.StatusBadRequest); return
            }
            if s.Timestamp == 0 { s.Timestamp = time.Now().UnixMilli() }
            mu.Lock(); sessions = append([]Session{s}, sessions...); mu.Unlock()
            w.WriteHeader(http.StatusCreated); return
        }
        mu.Lock(); defer mu.Unlock()
        if sessions == nil { _, _ = w.Write([]byte("[]")); return }
        _ = json.NewEncoder(w).Encode(sessions)
    })
    log.Println("TVSniffer console on :8080")
    log.Fatal(http.ListenAndServe(":8080", nil))
}
