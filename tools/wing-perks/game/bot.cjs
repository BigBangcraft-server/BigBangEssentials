// Os clientes de protocolo não precisam das receitas nem dos serializers visuais do Cobblemon.
const customPackets = { '1.21': { play: { toClient: { types: {
    packet_declare_recipes: 'restBuffer',
    packet_advancements: 'restBuffer',
    packet_entity_metadata: ['container', [
        { name: 'entityId', type: 'varint' },
        { name: 'raw', type: 'restBuffer' }
    ]]
} } } } }
const b=require('mineflayer').createBot({username:process.argv[2]==='AsaLua'?'AsaLua':'AsaSol',host:'127.0.0.1',port:26180,version:'1.21.1',auth:'offline',viewDistance:'tiny',customPackets})
b.on('kicked',msg=>console.log('kick',JSON.stringify(msg)))
b.on('messagestr',m=>console.log('message',m))
b._client.on('custom_payload',p=>{if(p.channel.includes('wing')) console.log('WINGS',p.data.toString('hex'))})
b._client.once("finish_configuration",()=>b._client.write("custom_payload",{channel:"minecraft:register",data:Buffer.from("bigminecraftaddons:wings/state_v1")}))
b.once('spawn',()=>{
 b._client.write('custom_payload',{channel:'minecraft:register',data:Buffer.from('bigminecraftaddons:wings/state_v1')})
 console.log('SPAWN')
 require('readline').createInterface({input:process.stdin}).on('line',a=>a==='exit'?b.quit():b.chat(a))
})
b._client.prependListener('advancements', p=>Object.assign(p,{reset:false,advancementMapping:[],identifiers:[],progressMapping:[]}))
b._client.prependListener('entity_metadata', p=>p.metadata=[])
