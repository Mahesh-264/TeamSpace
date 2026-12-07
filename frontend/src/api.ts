import axios from "axios";
export const api=axios.create({baseURL:import.meta.env.VITE_API_BASE_URL||"",headers:{"Content-Type":"application/json"}});
api.interceptors.request.use(c=>{const t=localStorage.getItem("teamspace_token"),o=localStorage.getItem("teamspace_org");if(t)c.headers.Authorization=`Bearer ${t}`;if(o)c.headers["X-Organization-Id"]=o;return c;});
api.interceptors.response.use(r=>r,e=>{if(e.response?.status===401&&localStorage.getItem("teamspace_token"))window.dispatchEvent(new Event("teamspace:unauthorized"));return Promise.reject(e);});
