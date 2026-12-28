import {writeFileSync} from "node:fs"
import {fileURLToPath} from "node:url"
import {deflateSync, crc32} from "node:zlib"
import {render, ANIMS, FPS, makeColors, toRGBA} from "./engine.mjs"

const integer=n=>{const b=Buffer.alloc(4);b.writeUInt32BE(n);return b}
function chunk(type,data) {
    const payload=Buffer.concat([Buffer.from(type),data])
    return Buffer.concat([integer(data.length),payload,integer(crc32(payload))])
}
for(const mode of ["light","dark"]) {
    for(const id of ["wave","greet","sleep","love","think","dance","idle","look","waiting"]) {
        const rows=[]
        const colors=makeColors("monochrome",mode)
        for(let i=0;i<Math.round(ANIMS[id].dur*FPS);i++) {
            const rgba=Buffer.from(toRGBA(render("telly",id,i/FPS,{theme:"monochrome",mode}),colors))
            for(let y=0;y<48;y++)rows.push(Buffer.concat([Buffer.from([0]),rgba.subarray(y*192,(y+1)*192)]))
        }
        const data=Buffer.concat([
            Buffer.from("89504e470d0a1a0a","hex"),
            chunk("IHDR",Buffer.concat([integer(48),integer(rows.length),Buffer.from([8,6,0,0,0])])),
            chunk("IDAT",deflateSync(Buffer.concat(rows))),
            chunk("IEND",Buffer.alloc(0))
        ])
        writeFileSync(fileURLToPath(new URL("../app/src/main/assets/"+id+"_"+mode+".png",import.meta.url)),data)
    }
}
